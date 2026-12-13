package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

/** Whether the IP literal [literal] is site-local (RFC 1918), link-local, loopback or in `fc00::/7`. Never resolves a name. */
internal expect fun isPrivateIpLiteral(literal: String): Boolean
