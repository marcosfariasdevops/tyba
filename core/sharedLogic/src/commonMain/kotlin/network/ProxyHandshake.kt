package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.ktor.utils.io.readByteArray
import io.ktor.utils.io.writeFully
import okio.IOException
import kotlin.io.encoding.Base64

private const val STATUS_OK = "200"
private const val STATUS_LOGIN = "407"

/**
 * Asks the HTTP proxy at the other end of this connection for a tunnel to [host]:[port], with [login]'s user and password when it has them.
 * The proxy gets the name as it is. Throws [ProxyAuthException] with [authMessage] when it wants another login.
 */
internal suspend fun Connection.httpConnect(host: String, port: Int, login: ProxySetting, authMessage: String) {
    // why: a line break or a space in the name would add a header or change the request line
    if (host.isEmpty() || host.any { it <= ' ' || it.code >= DELETE }) throw IOException("not a host name")
    val authority = if (':' in host) "[$host]:$port" else "$host:$port"
    val authorization = if (login.hasCredentials) "Proxy-Authorization: Basic " + Base64.encode("${login.user}:${login.password}".encodeToByteArray()) + "\r\n" else ""
    output.writeHead("CONNECT $authority HTTP/1.1\r\nHost: $authority\r\n$authorization\r\n")
    when (val status = input.readHead()?.substringBefore("\r\n")?.split(" ")?.getOrNull(1)) {
        STATUS_OK -> Unit
        STATUS_LOGIN -> throw ProxyAuthException(authMessage)
        else -> throw IOException("proxy refused $authority: $status")
    }
}

private const val DELETE = 0x7f
private const val SOCKS_VERSION: Byte = 5
private const val NO_LOGIN: Byte = 0
private const val LOGIN: Byte = 2
private const val LOGIN_VERSION: Byte = 1
private const val CONNECT: Byte = 1
private const val OK: Byte = 0
private const val IPV4: Byte = 1
private const val NAME: Byte = 3
private const val IPV6: Byte = 4
private const val PORT_SIZE = 2
private const val IPV4_BYTES = 4
private const val IPV6_BYTES = 16
private const val MAX_FIELD = 255
private const val BYTE = 0xff

/**
 * Asks the SOCKS5 proxy at the other end of this connection (RFC 1928) for one to [host]:[port], with [user] and [password] when [user] is set (RFC 1929).
 * The proxy gets a name unresolved. Throws [ProxyAuthException] with [authMessage] when it wants another login.
 */
internal suspend fun Connection.socks5Connect(host: String, port: Int, user: String, password: String, authMessage: String) {
    val methods = if (user.isEmpty()) byteArrayOf(NO_LOGIN) else byteArrayOf(NO_LOGIN, LOGIN)
    send(byteArrayOf(SOCKS_VERSION, methods.size.toByte()) + methods)
    val (version, method) = input.readByteArray(2)
    if (version != SOCKS_VERSION) throw IOException("not a SOCKS5 proxy")
    if (method !in methods) throw ProxyAuthException(authMessage)
    if (method == LOGIN) {
        send(byteArrayOf(LOGIN_VERSION) + field(user) + field(password))
        if (input.readByteArray(2)[1] != OK) throw ProxyAuthException(authMessage)
    }
    send(byteArrayOf(SOCKS_VERSION, CONNECT, 0) + target(host) + byteArrayOf((port shr Byte.SIZE_BITS).toByte(), port.toByte()))
    val (_, reply, _, bound) = input.readByteArray(4)
    if (reply != OK) throw IOException("SOCKS5 proxy refused $host:$port (reply $reply)")
    // why: the address the proxy bound comes before the peer's first byte, so it must be read whole and says nothing the app needs
    val boundSize = when (bound) {
        IPV4 -> IPV4_BYTES
        IPV6 -> IPV6_BYTES
        NAME -> input.readByteArray(1)[0].toInt() and BYTE
        else -> throw IOException("not a SOCKS5 reply")
    }
    input.readByteArray(boundSize + PORT_SIZE)
}

private suspend fun Connection.send(bytes: ByteArray) {
    output.writeFully(bytes)
    output.flush()
}

private fun target(host: String): ByteArray {
    if (!isIpLiteral(host)) return byteArrayOf(NAME) + field(host)
    val address = resolveLiteral(host.removeSurrounding("[", "]"))
    return byteArrayOf(if (address.isIpv4) IPV4 else IPV6) + address.bytes
}

/** [text] after its length, which one byte holds. */
private fun field(text: String): ByteArray {
    val bytes = text.encodeToByteArray()
    if (bytes.size !in 1..MAX_FIELD) throw IOException("SOCKS5 takes 1 to $MAX_FIELD bytes here, not ${bytes.size}")
    return byteArrayOf(bytes.size.toByte()) + bytes
}
