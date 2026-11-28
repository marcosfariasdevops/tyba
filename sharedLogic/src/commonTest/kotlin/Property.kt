package io.gitlab.marcosfariasdev.tyba.sharedlogic

import io.kotest.common.ExperimentalKotest
import io.kotest.property.PropTestConfig

// why: a fixed seed makes a CI run repeat locally, and the bounded count keeps the module's test time flat
@OptIn(ExperimentalKotest::class)
internal fun props(iterations: Int = 200): PropTestConfig = PropTestConfig(seed = 296L, iterations = iterations)
