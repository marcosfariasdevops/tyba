package main

import (
	"io"
	"log"
	"testing"
	"time"
)

func TestSwapStopsTheLastTunnel(t *testing.T) {
	first, second := silent(t), silent(t)
	publish(first, next())
	publish(second, next())
	if first.ctx.Err() == nil {
		t.Fatal("two tunnels run")
	}
	if current() != second {
		t.Fatal("the new tunnel is not the running one")
	}
	next()
	if second.ctx.Err() == nil || current() != nil {
		t.Fatal("a tunnel runs after the stop")
	}
}

func TestDropLeavesTheNextTunnelAlone(t *testing.T) {
	first, second := silent(t), silent(t)
	publish(first, next())
	publish(second, next())
	drop(first)
	if current() != second || second.ctx.Err() != nil {
		t.Fatal("dropping an old tunnel stopped the new one")
	}
	drop(second)
	if current() != nil {
		t.Fatal("the dropped tunnel is still the running one")
	}
}

func TestResumeFailsOnlyForATunnelThatStayedClosed(t *testing.T) {
	next()
	if tyba_tunnel_resume() != 0 {
		t.Fatal("there was nothing to open, and it failed")
	}
	tn := silent(t)
	publish(tn, next())
	if tyba_tunnel_resume() != 0 {
		t.Fatal("the running tunnel did not open its sockets")
	}
	tn.close()
	if tyba_tunnel_resume() == 0 {
		t.Fatal("a closed tunnel counts as open")
	}
	next()
}

func TestAStopEndsTheTurnOfAStartThatIsNotReady(t *testing.T) {
	its := next()
	tyba_tunnel_stop()
	tn := silent(t)
	if publish(tn, its) || current() != nil || tn.ctx.Err() == nil {
		t.Fatal("a stopped start runs")
	}
}

func TestNoNameIsLogged(t *testing.T) {
	if log.Writer() != io.Discard {
		t.Fatal("wireproxy would log the names the app looks up")
	}
}

func TestStopEndsTheWaitForAnAnswer(t *testing.T) {
	tn := silent(t)
	time.AfterFunc(200*time.Millisecond, tn.close)
	at := time.Now()
	if tn.answers(20 * time.Second) {
		t.Fatal("a silent server answered")
	}
	if took := time.Since(at); took > 5*time.Second {
		t.Fatal("waited on after the stop:", took)
	}
}

// silent is a tunnel to a port where nobody answers.
func silent(t *testing.T) *tunnel {
	private, _ := key(1)
	_, public := key(2)
	tn, err := start(config(private, public, 9))
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(tn.close)
	return tn
}
