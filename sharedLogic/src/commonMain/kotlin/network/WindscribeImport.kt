package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

/** The resolver inside a Windscribe tunnel, used when the generated config names none. */
public const val WINDSCRIBE_DNS: String = "10.255.255.1"

/** The UDP ports every Windscribe WireGuard server listens on, in the order the tunnel tries them (#1177). */
public val WINDSCRIBE_PORTS: List<Int> = listOf(443, 80, 53, 123, 1194, 65142)

/** The ports to try for a Windscribe server: [first], then the other [WINDSCRIBE_PORTS] in their order. */
public fun windscribePorts(first: Int): List<Int> = listOf(first) + (WINDSCRIBE_PORTS - first)

/** The port to try first: [remembered], the one that answered last (0 for none), else the generated config's. */
public fun WindscribeAccount.firstPort(remembered: Int): Int = remembered.takeIf { it > 0 } ?: port

/** The result of reading a Windscribe generator config. */
public sealed interface WindscribeImport {
    /** A usable account. */
    public data class Ok(val account: WindscribeAccount) : WindscribeImport

    /** The file is not a usable WireGuard config. */
    public data class Invalid(val problem: ConfigProblem) : WindscribeImport

    /** The config has no PresharedKey, which Windscribe needs. */
    public data object NoPresharedKey : WindscribeImport
}

/** Reads a config made by the Windscribe WireGuard generator. */
public fun parseWindscribeConfig(text: String): WindscribeImport {
    val config = try {
        parseWireGuardConfig("Windscribe", text)
    } catch (e: WireGuardConfigException) {
        return WindscribeImport.Invalid(e.problem)
    }
    val preshared = config.peer.presharedKey ?: return WindscribeImport.NoPresharedKey
    return WindscribeImport.Ok(
        WindscribeAccount(
            privateKey = config.privateKey,
            addresses = config.addresses,
            presharedKey = preshared,
            // why: the generator writes the port the user picked into the endpoint
            port = config.peer.endpointPort,
            dns = config.dns.ifEmpty { listOf(WINDSCRIBE_DNS) },
        ),
    )
}
