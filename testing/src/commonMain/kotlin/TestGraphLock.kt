package io.gitlab.marcosfariasdev.tyba.sharedlogic.lock

import io.gitlab.marcosfariasdev.tyba.testing.TestGraph

/** [graph]'s lock secrets. */
// why: named like the class so the tests keep their calls; the class takes its parts one by one, so a call with a graph resolves here
public fun LockSecrets(graph: TestGraph): LockSecrets = graph.lockSecrets
