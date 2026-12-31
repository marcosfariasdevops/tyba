package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

/**
 * The name to look the current Windows user up by, `DOMAIN\name`, or null when the JVM does not know it. An unqualified name is looked up among
 * local accounts first, so a domain user with a same-named local account would hand that account their files.
 */
public fun windowsAccountName(user: String? = System.getProperty("user.name"), domain: String? = System.getenv("USERDOMAIN")): String? {
    val name = user?.takeIf { it.isNotBlank() } ?: return null
    return domain?.takeIf { it.isNotBlank() }?.let { "$it\\$name" } ?: name
}
