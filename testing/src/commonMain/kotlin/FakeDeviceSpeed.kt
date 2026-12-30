package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

import kotlinx.coroutines.flow.MutableStateFlow

/** [DeviceSpeed] whose test only starts; [state] says how it went once a caller sets it. */
public class FakeDeviceSpeed : DeviceSpeed {
    override val state: MutableStateFlow<DeviceSpeedState> = MutableStateFlow(DeviceSpeedState())

    override fun test() {
        state.value = DeviceSpeedState(runs = true)
    }
}
