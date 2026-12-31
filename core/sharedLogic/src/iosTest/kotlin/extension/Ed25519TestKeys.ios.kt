@file:OptIn(DelicateCryptographyApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.EdDSA
import dev.whyoleg.cryptography.providers.cryptokit.CryptoKit

private val edDsa = CryptographyProvider.CryptoKit.get(EdDSA)

internal actual fun generateEd25519KeyPair(): Pair<ByteArray, ByteArray> {
    val keys = edDsa.keyPairGenerator(EdDSA.Curve.Ed25519).generateKeyBlocking()
    return keys.privateKey.encodeToByteArrayBlocking(EdDSA.PrivateKey.Format.RAW) to keys.publicKey.encodeToByteArrayBlocking(EdDSA.PublicKey.Format.RAW)
}

internal actual fun signEd25519(secret: ByteArray, message: ByteArray): ByteArray = edDsa.privateKeyDecoder(EdDSA.Curve.Ed25519)
    .decodeFromByteArrayBlocking(EdDSA.PrivateKey.Format.RAW, secret)
    .signatureGenerator()
    .generateSignatureBlocking(message)
