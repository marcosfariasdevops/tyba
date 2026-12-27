package main

import (
	"context"
	"errors"
	"net"
	"syscall"
	"testing"
	"time"
)

func TestTheListenerGoesOnAfterAFailedAccept(t *testing.T) {
	client, app := net.Pipe()
	defer client.Close()
	l := &tired{failures: 3, then: app}
	got, err := patient{l, context.Background()}.Accept()
	if err != nil || got != app {
		t.Fatal("the port is gone after a failed accept:", err)
	}
}

func TestAClosedListenerIsNotWaitedFor(t *testing.T) {
	l, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	_ = l.Close()
	if _, err := (patient{l, context.Background()}).Accept(); !errors.Is(err, net.ErrClosed) {
		t.Fatal("not the end of the listener:", err)
	}
}

func TestAStopEndsTheWaitOfAFailedAccept(t *testing.T) {
	ctx, cancel := context.WithCancel(context.Background())
	time.AfterFunc(100*time.Millisecond, cancel)
	done := make(chan error, 1)
	go func() {
		_, err := patient{&tired{failures: 1 << 30}, ctx}.Accept()
		done <- err
	}()
	select {
	case err := <-done:
		if err == nil {
			t.Fatal("a stopped tunnel accepted")
		}
	case <-time.After(5 * time.Second):
		t.Fatal("the listener outlives its tunnel")
	}
}

// tired is a listener of a process that has run out of descriptors for a while.
type tired struct {
	net.Listener
	failures int
	then     net.Conn
}

func (l *tired) Accept() (net.Conn, error) {
	if l.failures > 0 {
		l.failures--
		return nil, syscall.EMFILE
	}
	return l.then, nil
}
