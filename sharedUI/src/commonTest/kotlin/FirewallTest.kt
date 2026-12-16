package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedui.devices.HostFirewall
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.firewallCommands
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.hostFirewall
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FirewallTest {
    private fun linux(osRelease: String?) = hostFirewall("Linux", "OpenJDK 64-Bit Server VM", osRelease)

    @Test fun fedoraAndItsKinUseFirewalld() {
        assertEquals(HostFirewall.FIREWALLD, linux("NAME=\"Fedora Linux\"\nID=fedora\nVERSION_ID=45\n"))
        assertEquals(HostFirewall.FIREWALLD, linux("ID=\"rocky\"\nID_LIKE=\"rhel centos fedora\"\n"))
        assertEquals(HostFirewall.FIREWALLD, linux("ID=\"opensuse-tumbleweed\"\nID_LIKE=\"opensuse suse\"\n"))
    }

    @Test fun ubuntuAndItsKinUseUfw() {
        assertEquals(HostFirewall.UFW, linux("ID=ubuntu\nID_LIKE=debian\n"))
        assertEquals(HostFirewall.UFW, linux("ID=linuxmint\nID_LIKE=\"ubuntu debian\"\n"))
    }

    @Test fun anUnknownOrMissingOsReleaseIsOther() {
        assertEquals(HostFirewall.OTHER, linux("ID=arch\n"))
        assertEquals(HostFirewall.OTHER, linux(null))
    }

    @Test fun theJvmNamesWindowsMacAndAndroid() {
        assertEquals(HostFirewall.WINDOWS, hostFirewall("Windows 11", "OpenJDK", null))
        assertEquals(HostFirewall.MACOS, hostFirewall("Mac OS X", "OpenJDK", null))
        assertEquals(HostFirewall.ANDROID, hostFirewall("Linux", "Dalvik", null))
    }

    @Test fun theCommandsOpenTheBoundPortAndMdnsUnderOneName() {
        val firewalld = firewallCommands(HostFirewall.FIREWALLD, 47111)
        assertTrue("--service=tyba --add-port=47111/tcp" in firewalld, firewalld)
        assertTrue("--service=tyba --add-port=5353/udp" in firewalld, firewalld)
        assertTrue(firewalld.endsWith("--reload"), firewalld)
        val ufw = firewallCommands(HostFirewall.UFW, 47111)
        assertTrue("ports=47111/tcp|5353/udp" in ufw && "applications.d/tyba" in ufw, ufw)
        assertTrue("-LocalPort 47111" in firewallCommands(HostFirewall.WINDOWS, 47111))
    }

    @Test fun hostsWithNothingToRunGetNoCommands() = listOf(HostFirewall.MACOS, HostFirewall.ANDROID, HostFirewall.OTHER).forEach { assertEquals("", firewallCommands(it, 47110)) }
}
