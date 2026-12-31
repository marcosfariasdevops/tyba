package io.gitlab.marcosfariasdev.tyba.sharedlogic.fuzz

import kotlin.reflect.KClass

// why: a documented rejection of bad input is fine; any other throwable is a finding for Jazzer
internal inline fun rejecting(vararg allowed: KClass<out Throwable>, block: () -> Unit) {
    try {
        block()
    } catch (e: Throwable) {
        if (allowed.none { it.isInstance(e) }) throw e
    }
}

// why: Jazzer reads the time budget from the annotation, so one constant sets it for every target; it only applies with -Pfuzz
internal const val FUZZ_TIME = "30s"
