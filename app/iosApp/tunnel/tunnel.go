// Package main is the WireGuard client of the iOS app (docs/network.md, ADR 0009): wireproxy's own code as a library, since iOS lets no app
// start a program. scripts/ios/tunnel.sh builds and tests it. Nothing here may end the process, which is the app, so none of wireproxy's
// SpawnRoutine functions is used: they call log.Fatal.
package main

import (
	"context"
	"errors"
	"fmt"
	"net"
	"net/netip"
	"sync"
	"time"

	"github.com/go-ini/ini"
	"github.com/things-go/go-socks5"
	"github.com/things-go/go-socks5/bufferpool"
	"github.com/windtf/wireproxy"
	"golang.org/x/net/icmp"
	"golang.org/x/net/ipv4"
	"golang.org/x/net/ipv6"
	"golang.zx2c4.com/wireguard/conn"
	"golang.zx2c4.com/wireguard/device"
	"tyba/tunnel/netstack"
)

// why: the parsers' own words quote the value they refuse, which may be the private key, and the reason is shown on the screen
var errConfig = errors.New("the configuration of the tunnel cannot be read")

const (
	// why: 1700 bytes is wireguard-go's room for a packet on iOS, of which its own header takes 32
	maxPacket   = 1668
	pingTimeout = time.Second
	pingPause   = 50 * time.Millisecond
)

// tunnel is a running WireGuard interface with a SOCKS5 port on it.
type tunnel struct {
	dev    *device.Device
	inside *netstack.Net
	alive  []netip.Addr
	server *socks5.Server
	addr   string
	ctx    context.Context
	stop   context.CancelFunc

	mu       sync.Mutex
	listener net.Listener
}

// settings is what the config says, in the form each part takes it.
type settings struct {
	device   *wireproxy.DeviceSetting
	alive    []netip.Addr
	resolver resolver
	port     string
	login    socks5.StaticCredentials
}

// parse reads the file that WireGuardConfig.wireproxyConfig writes; wireproxy's own reader takes only a path, and the config holds a private key.
func parse(config string) (*settings, error) {
	file, err := ini.LoadSources(ini.LoadOptions{Insensitive: true, AllowShadows: true, AllowNonUniqueSections: true}, []byte(config))
	if err != nil {
		return nil, errConfig
	}
	conf := &wireproxy.DeviceConfig{MTU: 1420}
	if wireproxy.ParseInterface(file, conf) != nil || wireproxy.ParsePeers(file, &conf.Peers) != nil {
		return nil, errConfig
	}
	setting, err := wireproxy.CreateIPCRequest(conf)
	if err != nil {
		return nil, errConfig
	}
	setting.MTU = packetSize(setting.MTU, setting.DeviceAddr)
	socks := file.Section("Socks5")
	user, password := socks.Key("Username").String(), socks.Key("Password").String()
	if user == "" || password == "" {
		return nil, errors.New("no login for the local port")
	}
	port := socks.Key("BindAddress").String()
	if addr, err := netip.ParseAddrPort(port); err != nil || !addr.Addr().IsLoopback() {
		return nil, errors.New("the local port would be open to the network")
	}
	return &settings{
		device:   setting,
		alive:    conf.CheckAlive,
		resolver: resolver{system: len(setting.DNS) == 0, v6: prefersV6(file.Section("Resolve").Key("ResolveStrategy").String(), setting.DeviceAddr)},
		port:     port,
		login:    socks5.StaticCredentials{user: password},
	}, nil
}

// packetSize keeps the size that a config asks for within what the protocols allow: wireguard-go panics on a negative one.
func packetSize(asked int, addresses []netip.Addr) int {
	least := 576
	for _, addr := range addresses {
		if addr.Is6() {
			least = 1280
		}
	}
	return min(max(asked, least), maxPacket)
}

// prefersV6 is wireproxy's rule: IPv6 unless the config says otherwise or the tunnel has IPv4 alone.
func prefersV6(strategy string, addresses []netip.Addr) bool {
	if strategy == "ipv4" || strategy == "ipv6" {
		return strategy == "ipv6"
	}
	for _, addr := range addresses {
		if addr.Is6() {
			return true
		}
	}
	return false
}

// resolver looks names up through the tunnel, or as the system does when the config names no DNS server.
type resolver struct {
	inside *netstack.Net
	system bool
	v6     bool
}

func (r resolver) Resolve(ctx context.Context, name string) (context.Context, net.IP, error) {
	lookup := r.inside.LookupContextHost
	if r.system {
		lookup = net.DefaultResolver.LookupHost
	}
	found, err := lookup(ctx, name)
	if err != nil {
		return ctx, nil, err
	}
	var other net.IP
	for _, text := range found {
		addr, err := netip.ParseAddr(text)
		if err != nil {
			continue
		}
		if addr.Is6() == r.v6 {
			return ctx, addr.AsSlice(), nil
		}
		other = addr.AsSlice()
	}
	if other == nil {
		return ctx, nil, errors.New("no address")
	}
	return ctx, other, nil
}

// start opens the tunnel and its port; answers says when traffic flows.
func start(config string) (*tunnel, error) {
	conf, err := parse(config)
	if err != nil {
		return nil, err
	}
	link, inside, err := netstack.CreateNetTUN(conf.device.DeviceAddr, conf.device.DNS, conf.device.MTU)
	if err != nil {
		return nil, fmt.Errorf("the tunnel's network: %w", err)
	}
	ctx, cancel := context.WithCancel(context.Background())
	t := &tunnel{dev: device.NewDevice(link, conn.NewDefaultBind(), device.NewLogger(device.LogLevelSilent, "")), inside: inside, alive: conf.alive, ctx: ctx, stop: cancel, addr: conf.port}
	conf.resolver.inside = inside
	t.server = socks5.NewServer(
		socks5.WithDial(inside.DialContext),
		socks5.WithResolver(conf.resolver),
		socks5.WithAuthMethods([]socks5.Authenticator{socks5.UserPassAuthenticator{Credentials: conf.login}}),
		// why: the app only connects; the server's other commands open sockets that every device on the network reaches
		socks5.WithRule(&socks5.PermitCommand{EnableConnect: true}),
		socks5.WithBufferPool(bufferpool.NewPool(32*1024)),
	)
	if err := t.open(conf.device.IpcRequest); err != nil {
		t.close()
		return nil, err
	}
	return t, nil
}

func (t *tunnel) open(request string) error {
	if t.dev.IpcSet(request) != nil {
		return errConfig
	}
	if err := t.dev.Up(); err != nil {
		return err
	}
	return t.listen()
}

func (t *tunnel) listen() error {
	l, err := net.Listen("tcp", t.addr)
	if err != nil {
		return err
	}
	t.addr = l.Addr().String()
	t.listener = l
	go func() { _ = t.server.Serve(patient{l, t.ctx}) }()
	return nil
}

func (t *tunnel) port() int {
	t.mu.Lock()
	defer t.mu.Unlock()
	return t.listener.Addr().(*net.TCPAddr).Port
}

// answers waits until every address that the config names answers a ping through the tunnel.
func (t *tunnel) answers(timeout time.Duration) bool {
	ctx, cancel := context.WithTimeout(t.ctx, timeout)
	defer cancel()
	for _, addr := range t.alive {
		for !t.ping(ctx, addr) {
			select {
			case <-ctx.Done():
				return false
			case <-time.After(pingPause):
			}
		}
	}
	return ctx.Err() == nil
}

func (t *tunnel) ping(ctx context.Context, addr netip.Addr) bool {
	socket, err := t.inside.DialContext(ctx, "ping", addr.String())
	if err != nil {
		return false
	}
	defer socket.Close()
	kind, proto := icmp.Type(ipv4.ICMPTypeEcho), 1
	if addr.Is6() {
		kind, proto = ipv6.ICMPTypeEchoRequest, 58
	}
	echo, err := (&icmp.Message{Type: kind, Body: &icmp.Echo{Seq: 1, Data: []byte("tyba")}}).Marshal(nil)
	if err != nil {
		return false
	}
	_ = socket.SetDeadline(time.Now().Add(pingTimeout))
	if _, err := socket.Write(echo); err != nil {
		return false
	}
	reply := make([]byte, 128)
	n, err := socket.Read(reply)
	if err != nil {
		return false
	}
	m, err := icmp.ParseMessage(proto, reply[:n])
	return err == nil && (m.Type == ipv4.ICMPTypeEchoReply || m.Type == ipv6.ICMPTypeEchoReply)
}

// resume opens the sockets again that iOS took from a suspended app, on the same port.
func (t *tunnel) resume() error {
	t.mu.Lock()
	defer t.mu.Unlock()
	if t.ctx.Err() != nil {
		return t.ctx.Err()
	}
	// why: down and up also forgets the keys. The clock that ages them stops while the phone sleeps, so the client would go on for up to half
	// a minute with one that the server has dropped. Connections inside the tunnel stay open
	if err := t.dev.Down(); err != nil {
		return err
	}
	if err := t.dev.Up(); err != nil {
		return err
	}
	// why: the same port, which the app's connections already go to
	_ = t.listener.Close()
	return t.listen()
}

// close stops the tunnel and frees its port; a second call does nothing.
func (t *tunnel) close() {
	t.mu.Lock()
	defer t.mu.Unlock()
	t.stop()
	if t.listener != nil {
		_ = t.listener.Close()
	}
	t.dev.Close()
}
