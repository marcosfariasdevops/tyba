package main

import (
	"encoding/base64"
	"encoding/hex"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/netip"
	"net/url"
	"regexp"
	"runtime"
	"strings"
	"testing"
	"time"

	"tyba/tunnel/netstack"

	"golang.org/x/crypto/curve25519"
	"golang.org/x/net/dns/dnsmessage"
	"golang.zx2c4.com/wireguard/conn"
	"golang.zx2c4.com/wireguard/device"
)

const (
	login   = "run"
	bigSize = 4 << 20
)

// key makes a pair from one repeated byte, so no made-up key stands in the source.
func key(b byte) (private, public [32]byte) {
	for i := range private {
		private[i] = b
	}
	curve25519.ScalarBaseMult(&public, &private)
	return private, public
}

// server is a WireGuard peer in this process, with a web server on 10.9.0.1 inside the tunnel; and on fd09::1; it returns its UDP port.
func server(t *testing.T, private, client [32]byte) (*device.Device, int) {
	t.Helper()
	tun, inside, err := netstack.CreateNetTUN([]netip.Addr{netip.MustParseAddr("10.9.0.1"), netip.MustParseAddr("fd09::1")}, nil, 1420)
	if err != nil {
		t.Fatal(err)
	}
	probe, err := net.ListenPacket("udp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	port := probe.LocalAddr().(*net.UDPAddr).Port
	_ = probe.Close()
	dev := device.NewDevice(tun, conn.NewDefaultBind(), device.NewLogger(device.LogLevelSilent, ""))
	t.Cleanup(dev.Close)
	settings := fmt.Sprintf("private_key=%s\nlisten_port=%d\npublic_key=%s\nallowed_ip=10.9.0.2/32\nallowed_ip=fd09::2/128\n", hex.EncodeToString(private[:]), port, hex.EncodeToString(client[:]))
	if err := dev.Up(); err != nil {
		t.Fatal(err)
	}
	// why: with no IPv6 a device that opens its port twice, as it does when it goes up with one already set, may take another one
	if err := dev.IpcSet(settings); err != nil {
		t.Fatal(err)
	}
	names, err := inside.ListenUDP(&net.UDPAddr{Port: 53})
	if err != nil {
		t.Fatal(err)
	}
	go answerNames(names)
	listener, err := inside.ListenTCP(&net.TCPAddr{Port: 80})
	if err != nil {
		t.Fatal(err)
	}
	go func() {
		_ = http.Serve(listener, http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			if r.URL.Path == "/big" {
				_, _ = w.Write(make([]byte, bigSize))
				return
			}
			_, _ = fmt.Fprint(w, r.RemoteAddr)
		}))
	}()
	return dev, port
}

// answerNames knows both.test by both addresses of the server and old.test by the IPv4 one.
func answerNames(socket net.PacketConn) {
	question := make([]byte, 512)
	for {
		n, from, err := socket.ReadFrom(question)
		if err != nil {
			return
		}
		var m dnsmessage.Message
		if m.Unpack(question[:n]) != nil || len(m.Questions) != 1 {
			continue
		}
		q := m.Questions[0]
		m.Header = dnsmessage.Header{ID: m.ID, Response: true, RecursionAvailable: true}
		m.Additionals = nil
		head := dnsmessage.ResourceHeader{Name: q.Name, Type: q.Type, Class: q.Class, TTL: 60}
		switch {
		case q.Type == dnsmessage.TypeA:
			m.Answers = []dnsmessage.Resource{{Header: head, Body: &dnsmessage.AResource{A: netip.MustParseAddr("10.9.0.1").As4()}}}
		case q.Type == dnsmessage.TypeAAAA && q.Name.String() == "both.test.":
			m.Answers = []dnsmessage.Resource{{Header: head, Body: &dnsmessage.AAAAResource{AAAA: netip.MustParseAddr("fd09::1").As16()}}}
		}
		if answer, err := m.Pack(); err == nil {
			_, _ = socket.WriteTo(answer, from)
		}
	}
}

func config(private, server [32]byte, port int) string {
	b64 := base64.StdEncoding.EncodeToString
	return fmt.Sprintf(`[Interface]
PrivateKey = %s
Address = 10.9.0.2/32
DNS = 10.9.0.1
CheckAlive = 10.9.0.1

[Peer]
PublicKey = %s
Endpoint = 127.0.0.1:%d
AllowedIPs = 0.0.0.0/0, ::/0

[Socks5]
BindAddress = 127.0.0.1:0
Username = tyba
Password = %s

[Resolve]
ResolveStrategy = ipv4
`, b64(private[:]), b64(server[:]), port, login)
}

// connected is a tunnel to a server that answers.
func connected(t *testing.T) *tunnel {
	t.Helper()
	_, tn := pair(t, func(config string) string { return config })
	return tn
}

// pair is a server and a tunnel to it, with what edit makes of the config.
func pair(t *testing.T, edit func(string) string) (*device.Device, *tunnel) {
	t.Helper()
	clientPrivate, clientPublic := key(1)
	serverPrivate, serverPublic := key(2)
	dev, port := server(t, serverPrivate, clientPublic)
	tn, err := start(edit(config(clientPrivate, serverPublic, port)))
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(tn.close)
	if !tn.answers(10 * time.Second) {
		t.Fatal("no answer")
	}
	return dev, tn
}

// settle waits out the 20 ms in which a server takes a second handshake for a flood and drops it; the client asks again only after 5 s.
func settle() { time.Sleep(50 * time.Millisecond) }

func get(tn *tunnel, password, path string) (string, error) {
	return getFrom(tn, password, "http://10.9.0.1"+path)
}

func getFrom(tn *tunnel, password, address string) (string, error) {
	proxy := &url.URL{Scheme: "socks5", User: url.UserPassword("tyba", password), Host: fmt.Sprintf("127.0.0.1:%d", tn.port())}
	client := http.Client{Transport: &http.Transport{Proxy: http.ProxyURL(proxy), DisableKeepAlives: true}, Timeout: 30 * time.Second}
	response, err := client.Get(address)
	if err != nil {
		return "", err
	}
	defer func() { _ = response.Body.Close() }()
	body, err := io.ReadAll(response.Body)
	return string(body), err
}

func TestTrafficGoesThroughTheTunnel(t *testing.T) {
	tn := connected(t)
	from, err := get(tn, login, "/")
	if err != nil || !strings.HasPrefix(from, "10.9.0.2:") {
		t.Fatalf("the server saw %q, %v", from, err)
	}
	big, err := get(tn, login, "/big")
	if err != nil || len(big) != bigSize {
		t.Fatalf("got %d bytes, %v", len(big), err)
	}
}

func TestAWrongLoginIsRefused(t *testing.T) {
	if _, err := get(connected(t), "other", "/"); err == nil {
		t.Fatal("passed")
	}
}

func TestOnlyConnectionsAreServed(t *testing.T) {
	const associate, notAllowed = 3, 2
	client, err := net.Dial("tcp", fmt.Sprintf("127.0.0.1:%d", connected(t).port()))
	if err != nil {
		t.Fatal(err)
	}
	defer func() { _ = client.Close() }()
	_ = client.SetDeadline(time.Now().Add(10 * time.Second))
	reply := make([]byte, 2)
	for _, message := range []string{"\x05\x01\x02", "\x01\x04tyba\x03" + login} {
		if _, err := io.WriteString(client, message); err != nil {
			t.Fatal(err)
		}
		if _, err := io.ReadFull(client, reply); err != nil {
			t.Fatal(err)
		}
	}
	if _, err := client.Write([]byte{5, associate, 0, 1, 0, 0, 0, 0, 0, 0}); err != nil {
		t.Fatal(err)
	}
	if _, err := io.ReadFull(client, reply); err != nil || reply[1] != notAllowed {
		t.Fatal("the server answered", reply, err)
	}
}

func TestResumeKeepsThePort(t *testing.T) {
	tn := connected(t)
	port := tn.port()
	for range 3 {
		settle()
		if err := tn.resume(); err != nil {
			t.Fatal(err)
		}
		if tn.port() != port {
			t.Fatal("the port moved")
		}
		if _, err := get(tn, login, "/"); err != nil {
			t.Fatal(err)
		}
	}
}

func TestResumeOpensAPortThatWasTaken(t *testing.T) {
	tn := connected(t)
	_ = tn.listener.Close()
	if _, err := get(tn, login, "/"); err == nil {
		t.Fatal("the port still answers")
	}
	settle()
	if err := tn.resume(); err != nil {
		t.Fatal(err)
	}
	if _, err := get(tn, login, "/"); err != nil {
		t.Fatal(err)
	}
}

func TestAClosedTunnelLeavesNothing(t *testing.T) {
	private, _ := key(1)
	_, public := key(2)
	before := runtime.NumGoroutine()
	tn, err := start(config(private, public, 9))
	if err != nil {
		t.Fatal(err)
	}
	tn.close()
	tn.close()
	if tn.resume() == nil {
		t.Fatal("a closed tunnel opened again")
	}
	if _, err := net.Dial("tcp", tn.addr); err == nil {
		t.Fatal("the port is still open")
	}
	for end := time.Now().Add(10 * time.Second); runtime.NumGoroutine() > before; time.Sleep(50 * time.Millisecond) {
		if time.Now().After(end) {
			t.Fatal(runtime.NumGoroutine()-before, "goroutines go on")
		}
	}
}

func TestASilentServerDoesNotAnswer(t *testing.T) {
	if silent(t).answers(1500 * time.Millisecond) {
		t.Fatal("answered")
	}
}

func TestABadConfigIsRefused(t *testing.T) {
	private, _ := key(1)
	_, public := key(2)
	good := config(private, public, 9)
	for name, text := range map[string]string{
		"empty":    "",
		"no key":   "[Interface]\nAddress = 10.9.0.2/32\n",
		"no login": strings.Replace(good, "Username = tyba", "", 1),
	} {
		if tn, err := start(text); err == nil {
			tn.close()
			t.Error(name, "was taken")
		}
	}
}

func TestAServerWithIPv6AloneAnswers(t *testing.T) {
	pair(t, func(config string) string {
		return strings.NewReplacer("Address = 10.9.0.2/32", "Address = fd09::2/128", "CheckAlive = 10.9.0.1", "CheckAlive = fd09::1").Replace(config)
	})
}

// why: a server drops a key after 3 minutes, and the clock that would tell the client stops while the phone sleeps
func TestResumeMakesNewKeys(t *testing.T) {
	var port string
	dev, tn := pair(t, func(config string) string {
		port = regexp.MustCompile(`Endpoint = .*:(\d+)`).FindStringSubmatch(config)[1]
		return config
	})
	if err := dev.Down(); err != nil {
		t.Fatal(err)
	}
	if err := dev.Up(); err != nil {
		t.Fatal(err)
	}
	// why: with no IPv6 the device forgets its port as it goes down
	if err := dev.IpcSet("listen_port=" + port + "\n"); err != nil {
		t.Fatal(err)
	}
	settle()
	if err := tn.resume(); err != nil {
		t.Fatal(err)
	}
	if !tn.answers(3 * time.Second) {
		t.Fatal("the way back is slow")
	}
}

// why: a packet on its way out used to meet a closed channel, which ends the process
func TestClosingUnderTrafficEndsNothing(t *testing.T) {
	tn := connected(t)
	for range 8 {
		go func() {
			for tn.ctx.Err() == nil {
				_, _ = get(tn, login, "/")
				_, _ = tn.inside.LookupContextHost(tn.ctx, "example.com")
			}
		}()
		go func() {
			for tn.ctx.Err() == nil {
				tn.ping(tn.ctx, tn.alive[0])
			}
		}()
	}
	time.Sleep(300 * time.Millisecond)
	tn.close()
}

func TestTheReasonNamesNoKey(t *testing.T) {
	private, _ := key(1)
	_, public := key(2)
	good := config(private, public, 9)
	secret := strings.TrimRight(base64.StdEncoding.EncodeToString(private[:]), "=")
	for name, text := range map[string]string{
		"no padding": strings.Replace(good, secret+"=", secret, 1),
		"too short":  strings.Replace(good, secret+"=", secret[:40], 1),
		"not a line": strings.Replace(good, "PrivateKey = ", "PrivateKey ", 1),
	} {
		_, err := start(text)
		if err == nil {
			t.Fatal(name, "passed")
		}
		if strings.Contains(err.Error(), secret[:10]) {
			t.Fatal(name, "shows the key")
		}
	}
}

func TestThePortIsOnThisDeviceAlone(t *testing.T) {
	private, _ := key(1)
	_, public := key(2)
	for _, address := range []string{"", ":1080", "0.0.0.0:0", "192.0.2.1:0"} {
		if _, err := start(strings.Replace(config(private, public, 9), "127.0.0.1:0", address, 1)); err == nil {
			t.Fatal("listens on", address)
		}
	}
}

func TestNamesAreLookedUpInsideTheTunnel(t *testing.T) {
	_, tn := pair(t, func(config string) string {
		return strings.Replace(config, "Address = 10.9.0.2/32", "Address = 10.9.0.2/32, fd09::2/128", 1)
	})
	for _, want := range []struct {
		name, address string
		v6            bool
	}{{"both.test", "10.9.0.1", false}, {"both.test", "fd09::1", true}, {"old.test", "10.9.0.1", true}} {
		_, found, err := resolver{inside: tn.inside, v6: want.v6}.Resolve(tn.ctx, want.name)
		if err != nil || !found.Equal(net.ParseIP(want.address)) {
			t.Error(want, "gave", found, err)
		}
	}
	if from, err := getFrom(tn, login, "http://old.test/"); err != nil || !strings.HasPrefix(from, "10.9.0.2:") {
		t.Fatalf("the server saw %q, %v", from, err)
	}
}

// why: a negative size used to end the process with the first packet, and iOS has room for 1700 bytes alone
func TestThePacketSizeStaysInBounds(t *testing.T) {
	private, _ := key(1)
	_, public := key(2)
	good := config(private, public, 9)
	both := strings.Replace(good, "Address = 10.9.0.2/32", "Address = 10.9.0.2/32, fd09::2/128", 1)
	for _, c := range []struct {
		config, mtu string
		want        int
	}{{good, "-1", 576}, {good, "0", 576}, {both, "576", 1280}, {good, "1380", 1380}, {good, "9000000", 1668}} {
		conf, err := parse(strings.Replace(c.config, "[Peer]", "MTU = "+c.mtu+"\n\n[Peer]", 1))
		if err != nil {
			t.Fatal(err)
		}
		if conf.device.MTU != c.want {
			t.Error(c.mtu, "became", conf.device.MTU)
		}
	}
	_, tn := pair(t, func(config string) string { return strings.Replace(config, "[Peer]", "MTU = -1\n\n[Peer]", 1) })
	if _, err := get(tn, login, "/"); err != nil {
		t.Fatal(err)
	}
}
