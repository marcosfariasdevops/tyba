package io.gitlab.marcosfariasdev.tyba.desktop.awake

import com.sun.jna.Pointer
import io.gitlab.marcosfariasdev.tyba.desktop.portalSleepBlocker

internal class RecordedPortal : RecordedSystem {
    private val requests = mutableMapOf<Int, Long>()
    private var next = 0
    override var refuses = false
    override val blocker = portalSleepBlocker(
        inhibit = { flags ->
            check(!refuses)
            (next++).also { requests[it] = flags }
        },
        close = { requests.remove(it) },
    )

    // why: the portal's flags, 4 for suspend and 8 for idle
    override fun held() = requests.values.any { it and 4L != 0L } to requests.values.any { it and 8L != 0L }
}

internal class RecordedMac : RecordedSystem {
    private val assertions = mutableMapOf<Int, String>()
    private var next = 0
    override var refuses = false
    override val blocker = macSleepBlocker(
        object : PowerAssertions {
            override fun create(type: String, name: String): Int? = if (refuses) null else (next++).also { assertions[it] = type }
            override fun release(id: Int) {
                checkNotNull(assertions.remove(id))
            }
        },
    )

    override fun held() = ("PreventUserIdleSystemSleep" in assertions.values) to ("PreventUserIdleDisplaySleep" in assertions.values)
}

internal class RecordedWindows : RecordedSystem {
    private val set = mutableListOf<Int>()
    private val request = Pointer.createConstant(1)
    var created = 0
    override var refuses = false
    override val blocker = windowsSleepBlocker(
        {
            object : PowerRequests {
                override fun PowerCreateRequest(context: ReasonContext): Pointer {
                    created++
                    return request
                }

                override fun PowerSetRequest(request: Pointer, type: Int): Boolean = !refuses && set.add(type)

                override fun PowerClearRequest(request: Pointer, type: Int): Boolean = set.remove(type)
            }
        },
    )

    // why: POWER_REQUEST_TYPE, 1 is SystemRequired and 0 DisplayRequired
    override fun held() = (1 in set) to (0 in set)
}
