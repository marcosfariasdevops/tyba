package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

// why: Kotlin/Native cannot catch a stack overflow, it ends the process. The converter refuses elements nested past its own limit, so what is
// left open is only a recursion inside the XML parser
internal actual fun readFb2Protected(block: () -> Fb2Book): Fb2Book = block()
