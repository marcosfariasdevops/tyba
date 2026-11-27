package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The VPN providers Tyba can set up an account for. */
public enum class ProviderKind { MULLVAD, WINDSCRIBE }

// why: these are secrets kept device-only (ADR 0094), so no toString prints them

/** What the device stores for one provider account. */
@Serializable
public sealed interface ProviderAccount {
    /** Which provider this account belongs to. */
    public val kind: ProviderKind
}

@SerialName("mullvad")
/** A Mullvad account with this device registered on it. */
@Serializable
public data class MullvadAccount(
    val accountNumber: String,
    val deviceId: String,
    val deviceName: String,
    val privateKey: String,
    val ipv4Address: String,
    val ipv6Address: String? = null,
) : ProviderAccount {
    override val kind: ProviderKind get() = ProviderKind.MULLVAD

    /** Never prints the account number or the private key. */
    override fun toString(): String = "MullvadAccount(deviceName=$deviceName)"
}

@SerialName("windscribe")
/** A Windscribe account imported from a generated WireGuard config. */
@Serializable
public data class WindscribeAccount(
    val privateKey: String,
    val addresses: List<String>,
    val presharedKey: String,
    val port: Int,
    val dns: List<String>,
) : ProviderAccount {
    override val kind: ProviderKind get() = ProviderKind.WINDSCRIBE

    /** Never prints the private key or the PresharedKey. */
    override fun toString(): String = "WindscribeAccount(port=$port)"
}
