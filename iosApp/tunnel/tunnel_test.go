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
	if err := dev.IpcSet(settings); err != nil {
		t.Fatal(err)
	}
	if err := dev.Up(); err != nil {
		t.Fatal(err)
	}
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

func get(tn *tunnel, password, path string) (string, error) {
	proxy := &url.URL{Scheme: "socks5", User: url.UserPassword("tyba", password), Host: fmt.Sprintf("127.0.0.1:%d", tn.port())}
	client := http.Client{Transport: &http.Transport{Proxy: http.ProxyURL(proxy), DisableKeepAlives: true}, Timeout: 30 * time.Second}
	response, err := client.Get("http://10.9.0.1" + path)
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
	// why: the device forgets its port as it goes down
	if err := dev.IpcSet("listen_port=" + port + "\n"); err != nil {
		t.Fatal(err)
	}
	if err := dev.Up(); err != nil {
		t.Fatal(err)
	}
	if err := tn.resume(); err != nil {
		t.Fatal(err)
	}
	at := time.Now()
	if !tn.answers(10 * time.Second) {
		t.Fatal("nothing passes after", time.Since(at))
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
