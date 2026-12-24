package io.gitlab.marcosfariasdev.tyba.sharedui.devices

// why: iOS has no firewall a person could open a port in
internal actual fun thisHostFirewall(): HostFirewall = HostFirewall.OTHER
