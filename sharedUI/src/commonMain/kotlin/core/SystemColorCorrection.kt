package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import kotlinx.coroutines.CoroutineDispatcher

internal enum class OsCorrectionType { PROTANOPIA, DEUTERANOPIA, TRITANOPIA }

internal sealed interface OsCorrection {
    // why: the OS ships no correction
    data object None : OsCorrection

    // why: the OS may have one but its state cannot be read
    data object Unknown : OsCorrection

    // why: the first read has not finished, so no row may offer or warn about the OS yet
    data object Loading : OsCorrection

    data class Known(val on: Boolean, val type: OsCorrectionType?, val kde: Boolean = false) : OsCorrection
}

internal fun OsCorrection.wholeAppOffered(): Boolean = when (this) {
    OsCorrection.Loading -> false
    OsCorrection.None, OsCorrection.Unknown -> true
    is OsCorrection.Known -> !on && kde
}

@Composable
internal expect fun systemColorCorrection(ioDispatcher: CoroutineDispatcher): OsCorrection

@Composable
internal expect fun rememberOpenSystemColorCorrection(): () -> Boolean

internal expect fun isMacOs(): Boolean
