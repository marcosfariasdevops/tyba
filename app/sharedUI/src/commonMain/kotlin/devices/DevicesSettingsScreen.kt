package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel

/**
 * Settings › Devices, sync & backup as the page Settings draws through the slot the app shell passes: [DevicesSettings] over [DevicesViewModel] and
 * [PairingViewModel], taken from the graph. [onJoinWatch] opens Watch together's link entry, from App; [pages] are the tiles
 * of the category's other pages.
 */
@Composable
internal fun DevicesSettingsScreen(
    onJoinWatch: () -> Unit,
    devicesViewModel: DevicesViewModel = koinViewModel(),
    pairingViewModel: PairingViewModel = koinViewModel(),
    pages: @Composable () -> Unit = {},
) {
    val devices by devicesViewModel.uiState.collectAsStateWithLifecycle()
    // why: collected by the dialog that reads it, so nothing runs for the pairing flow while no dialog is open
    val pairing: @Composable () -> PairingUiState = { pairingViewModel.uiState.collectAsStateWithLifecycle().value }
    val events = remember(devicesViewModel, onJoinWatch) {
        DevicesEvents(
            devicesViewModel::setSyncOn,
            devicesViewModel::setPaused,
            devicesViewModel::rename,
            devicesViewModel::syncNow,
            devicesViewModel::setReachable,
            devicesViewModel::setPolicy,
            devicesViewModel::setWifiNetworks,
            devicesViewModel::setVpn,
            devicesViewModel::setRelay,
            devicesViewModel::setSyncType,
            devicesViewModel::openDevice,
            devicesViewModel::closeDevice,
            devicesViewModel::checkDevice,
            devicesViewModel::setAddress,
            devicesViewModel::removeDevice,
            devicesViewModel::restore,
            devicesViewModel::discard,
            onJoinWatch,
        )
    }
    DevicesSettings(devices, events, pairing, pairingViewModel.events, null, pages)
}
