package main

import (
	"context"
	"errors"
	"net"
	"time"
)

const (
	acceptPause    = 50 * time.Millisecond
	maxAcceptPause = time.Second
)

// patient is a listener that goes on after a failed accept: the SOCKS5 server closes its port at the first one, and this one shares the app's
// descriptors, which can run out for a moment.
type patient struct {
	net.Listener
	ctx context.Context
}

func (l patient) Accept() (net.Conn, error) {
	pause := acceptPause
	for {
		c, err := l.Listener.Accept()
		if err == nil || errors.Is(err, net.ErrClosed) {
			return c, err
		}
		select {
		case <-l.ctx.Done():
			return nil, err
		case <-time.After(pause):
		}
		pause = min(2*pause, maxAcceptPause)
	}
}
