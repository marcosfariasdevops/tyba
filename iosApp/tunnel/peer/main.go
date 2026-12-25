// Command peer is the WireGuard server of scripts/ios/tunnel-proof.sh. Inside its tunnel it is 1.1.1.1: it answers the client's ping, gives its
// own address for every name, and passes connections to one TCP port on to the same port of this machine.
//
// Usage: go run ./peer <tcp port> <file for the client's config>
package main

import (
	"context"
	"crypto/rand"
	"encoding/base64"
	"encoding/hex"
	"fmt"
	"io"
	"log"
	"net"
	"net/netip"
	"os"
	"strconv"

	"golang.org/x/crypto/curve25519"
	"golang.org/x/net/dns/dnsmessage"
	"golang.zx2c4.com/wireguard/conn"
	"golang.zx2c4.com/wireguard/device"
	"golang.zx2c4.com/wireguard/tun/netstack"
)

var here = [4]byte{1, 1, 1, 1}

const (
	client      = "10.9.0.2/32"
	nameSeconds = 5
	queryBytes  = 1500
)

func main() {
	if len(os.Args) != 3 {
		log.Fatal("usage: peer <tcp port> <file for the client's config>")
	}
	port, err := strconv.Atoi(os.Args[1])
	check(err)
	inside := serve(os.Args[2])
	names, err := inside.ListenUDP(&net.UDPAddr{Port: 53})
	check(err)
	go answerNames(names)
	listener, err := inside.ListenTCP(&net.TCPAddr{Port: port})
	check(err)
	fmt.Println("peer: ready")
	for {
		from, err := listener.Accept()
		check(err)
		fmt.Println("peer: connection")
		go pass(from, fmt.Sprintf("127.0.0.1:%d", port))
	}
}

// serve starts the server and writes the config of its one client; it returns the network inside the tunnel.
func serve(config string) *netstack.Net {
	tun, inside, err := netstack.CreateNetTUN([]netip.Addr{netip.AddrFrom4(here)}, nil, device.DefaultMTU)
	check(err)
	dev := device.NewDevice(tun, conn.NewDefaultBind(), device.NewLogger(device.LogLevelError, "peer: "))
	port := freePort()
	server, serverPublic := newKey()
	own, public := newKey()
	check(dev.IpcSet(fmt.Sprintf("private_key=%s\nlisten_port=%d\npublic_key=%s\nallowed_ip=%s\n", hex.EncodeToString(server), port, hex.EncodeToString(public), client)))
	check(dev.Up())
	b64 := base64.StdEncoding.EncodeToString
	text := fmt.Sprintf("[Interface]\nPrivateKey = %s\nAddress = %s\nDNS = 1.1.1.1\n\n[Peer]\nPublicKey = %s\nEndpoint = 127.0.0.1:%d\nAllowedIPs = 0.0.0.0/0\n", b64(own), client, b64(serverPublic), port)
	check(os.WriteFile(config, []byte(text), 0o600))
	return inside
}

func newKey() (private, public []byte) {
	private = make([]byte, curve25519.ScalarSize)
	_, _ = rand.Read(private)
	public, err := curve25519.X25519(private, curve25519.Basepoint)
	check(err)
	return private, public
}

func freePort() int {
	probe, err := net.ListenPacket("udp", "127.0.0.1:0")
	check(err)
	defer func() { _ = probe.Close() }()
	return probe.LocalAddr().(*net.UDPAddr).Port
}

func answerNames(names net.PacketConn) {
	query := make([]byte, queryBytes)
	for {
		n, from, err := names.ReadFrom(query)
		check(err)
		var message dnsmessage.Message
		if message.Unpack(query[:n]) != nil || len(message.Questions) != 1 {
			continue
		}
		question := message.Questions[0]
		message.Response, message.Answers, message.Additionals = true, nil, nil
		// why: with no answer to the question about IPv6 the client takes this one
		if question.Type == dnsmessage.TypeA {
			head := dnsmessage.ResourceHeader{Name: question.Name, Class: question.Class, TTL: nameSeconds}
			message.Answers = []dnsmessage.Resource{{Header: head, Body: &dnsmessage.AResource{A: here}}}
		}
		if reply, err := message.Pack(); err == nil {
			_, _ = names.WriteTo(reply, from)
		}
	}
}

func pass(from net.Conn, address string) {
	defer func() { _ = from.Close() }()
	to, err := (&net.Dialer{}).DialContext(context.Background(), "tcp", address)
	if err != nil {
		return
	}
	defer func() { _ = to.Close() }()
	ended := make(chan struct{}, 2)
	for _, way := range [][2]net.Conn{{from, to}, {to, from}} {
		go func() {
			_, _ = io.Copy(way[0], way[1])
			ended <- struct{}{}
		}()
	}
	<-ended
}

func check(err error) {
	if err != nil {
		log.Fatal(err)
	}
}
