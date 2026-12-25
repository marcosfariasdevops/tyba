// Package main is the WireGuard client of the iOS app (docs/network.md, ADR 0009): wireproxy's own code as a library, since iOS lets no app
// start a program. scripts/ios/tunnel.sh builds and tests it. Nothing here may end the process, which is the app, so none of wireproxy's
// SpawnRoutine functions is used: they call log.Fatal.
package main

import (
	"context"
	"errors"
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
	"golang.zx2c4.com/wireguard/device"
)

const (
	pingTimeout = time.Second
	pingPause   = 50 * time.Millisecond
)

// tunnel is a running WireGuard interface with a SOCKS5 port on it.
type tunnel struct {
	tun    *wireproxy.VirtualTun
	server *socks5.Server
	addr   string
	ctx    context.Context
	stop   context.CancelFunc

	mu       sync.Mutex
	listener net.Listener
}

// parse reads the file that WireGuardConfig.wireproxyConfig writes; wireproxy's own reader takes only a path, and the config holds a private key.
func parse(config string) (*wireproxy.Configuration, *wireproxy.Socks5Config, error) {
	file, err := ini.LoadSources(ini.LoadOptions{Insensitive: true, AllowShadows: true, AllowNonUniqueSections: true}, []byte(config))
	if err != nil {
		return nil, nil, err
	}
	dev := &wireproxy.DeviceConfig{MTU: 1420}
	if err := wireproxy.ParseInterface(file, dev); err != nil {
		return nil, nil, err
	}
	if err := wireproxy.ParsePeers(file, &dev.Peers); err != nil {
		return nil, nil, err
	}
	socks := file.Section("Socks5")
	conf := &wireproxy.Socks5Config{BindAddress: socks.Key("BindAddress").String(), Username: socks.Key("Username").String(), Password: socks.Key("Password").String()}
	if conf.Username == "" || conf.Password == "" {
		return nil, nil, errors.New("no login for the local port")
	}
	strategy := file.Section("Resolve").Key("ResolveStrategy").MustString("auto")
	return &wireproxy.Configuration{Device: dev, Resolve: &wireproxy.ResolveConfig{ResolveStrategy: strategy}}, conf, nil
}

// start opens the tunnel and its port; answers says when traffic flows.
func start(config string) (*tunnel, error) {
	conf, socks, err := parse(config)
	if err != nil {
		return nil, err
	}
	tun, err := wireproxy.StartWireguard(conf, device.LogLevelSilent)
	if err != nil {
		return nil, err
	}
	ctx, cancel := context.WithCancel(context.Background())
	t := &tunnel{tun: tun, ctx: ctx, stop: cancel, addr: socks.BindAddress}
	t.server = socks5.NewServer(
		socks5.WithDial(tun.Tnet.DialContext),
		socks5.WithResolver(tun),
		socks5.WithAuthMethods([]socks5.Authenticator{socks5.UserPassAuthenticator{Credentials: socks5.StaticCredentials{socks.Username: socks.Password}}}),
		// why: the app only connects; the server's other commands open sockets that every device on the network reaches
		socks5.WithRule(&socks5.PermitCommand{EnableConnect: true}),
		socks5.WithBufferPool(bufferpool.NewPool(32*1024)),
	)
	if err := t.listen(); err != nil {
		t.close()
		return nil, err
	}
	return t, nil
}

func (t *tunnel) listen() error {
	l, err := net.Listen("tcp", t.addr)
	if err != nil {
		return err
	}
	t.addr = l.Addr().String()
	t.listener = l
	go func() { _ = t.server.Serve(l) }()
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
	for _, addr := range t.tun.Conf.CheckAlive {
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
	socket, err := t.tun.Tnet.DialContext(ctx, "ping", addr.String())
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
	if err := t.tun.Dev.BindUpdate(); err != nil {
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
	t.tun.Dev.Close()
}
