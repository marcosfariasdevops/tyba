package main

import "golang.zx2c4.com/wireguard/device"

// why: wireguard-go caps its buffers lowest on iOS, for the memory a Network Extension may use, which this app is not. Once they are used up, the
// goroutine that receives can wait for the one that sends, and that one for a buffer, for good
func init() { device.PreallocatedBuffersPerPool = 0 }
