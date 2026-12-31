@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.value
import platform.darwin.KERN_SUCCESS
import platform.darwin.MACH_TASK_BASIC_INFO
import platform.darwin.integer_tVar
import platform.darwin.mach_msg_type_number_tVar
import platform.darwin.mach_task_basic_info
import platform.darwin.mach_task_self_
import platform.darwin.task_info

// why: iOS has no Java heap and no /proc, so this gives the process's own figures under the names procStatusProbe uses
public actual fun heapProbe(): MemoryProbe = MemoryProbe {
    memScoped {
        val info = alloc<mach_task_basic_info>()
        val count = alloc<mach_msg_type_number_tVar>().apply { value = (sizeOf<mach_task_basic_info>() / sizeOf<integer_tVar>()).convert() }
        val status = task_info(mach_task_self_, MACH_TASK_BASIC_INFO.convert(), info.ptr.reinterpret(), count.ptr)
        if (status == KERN_SUCCESS) mapOf("rss" to info.resident_size.toLong() / 1024, "peak" to info.resident_size_max.toLong() / 1024) else emptyMap()
    }
}
