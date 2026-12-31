package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

// why: commonTest also runs on the Android host, so the test key pair and signature come from the jvmSharedTest actual
internal expect fun generateEd25519KeyPair(): Pair<ByteArray, ByteArray>

internal expect fun signEd25519(secret: ByteArray, message: ByteArray): ByteArray
