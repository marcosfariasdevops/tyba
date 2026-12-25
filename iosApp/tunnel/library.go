package main

/*
#include <stdint.h>
#include <stdlib.h>
*/
import "C"

import (
	"io"
	"log"
	"sync"
	"time"
	"unsafe"
)

// The answers of tyba_tunnel_start: a port above 0, or one of these.
const (
	failed   = -1
	noAnswer = -2
)

var (
	running   *tunnel
	runningMu sync.Mutex
)

// why: wireproxy writes each name it looks up to Go's log, and no name the app contacts goes to a log
func init() { log.SetOutput(io.Discard) }

func swap(next *tunnel) {
	runningMu.Lock()
	last := running
	running = next
	runningMu.Unlock()
	if last != nil {
		last.close()
	}
}

func current() *tunnel {
	runningMu.Lock()
	defer runningMu.Unlock()
	return running
}

// tyba_tunnel_start stops the running tunnel, starts one from config and waits until its server answers. It returns the SOCKS5 port on
// 127.0.0.1, -1 with the reason in error, or -2 when the server did not answer in time or the tunnel was stopped meanwhile.
//
//export tyba_tunnel_start
func tyba_tunnel_start(config *C.char, millis C.int, reason *C.char, size C.int) C.int {
	swap(nil)
	t, err := start(C.GoString(config))
	if err != nil {
		tell(err.Error(), reason, size)
		return failed
	}
	swap(t)
	if !t.answers(time.Duration(millis) * time.Millisecond) {
		drop(t)
		return noAnswer
	}
	return C.int(t.port())
}

// drop stops t, and leaves a tunnel that took its place alone.
func drop(t *tunnel) {
	runningMu.Lock()
	if running == t {
		running = nil
	}
	runningMu.Unlock()
	t.close()
}

func tell(text string, out *C.char, size C.int) {
	if size <= 0 {
		return
	}
	room := unsafe.Slice((*byte)(unsafe.Pointer(out)), int(size))
	room[copy(room[:len(room)-1], text)] = 0
}

// tyba_tunnel_resume opens the running tunnel's sockets again after iOS suspended the app; returns 0, also with no tunnel,
// or -1 when a socket stayed closed.
//
//export tyba_tunnel_resume
func tyba_tunnel_resume() C.int {
	if t := current(); t != nil && t.resume() != nil {
		return failed
	}
	return 0
}

//export tyba_tunnel_stop
func tyba_tunnel_stop() { swap(nil) }

func main() {}
