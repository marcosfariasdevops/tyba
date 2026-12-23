package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.notOnIos

internal actual fun spkiOf(der: ByteArray): ByteArray = notOnIos("reading a device certificate; SecCertificateCopyKey and a DER prefix would do it")

internal actual fun ecPrivateKeyPkcs8(pkcs8: ByteArray): ByteArray = notOnIos("reading a device key; SecKeyCreateWithData takes X9.63, so it needs the PKCS#8 wrapper")

internal actual fun generateDeviceIdentity(): DeviceIdentity = notOnIos("making a device identity; SecKeyCreateRandomKey and a DER writer for the certificate would do it")
