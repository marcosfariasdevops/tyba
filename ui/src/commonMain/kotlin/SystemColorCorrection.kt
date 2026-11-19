package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.Composable

internal enum class OsCorrectionType { PROTANOPIA, DEUTERANOPIA, TRITANOPIA }

internal sealed interface OsCorrection {
    // why: the OS ships no correction
    data object None : OsCorrection

    // why: the OS may have one but its state cannot be read
    data object Unknown : OsCorrection

    data class Known(val on: Boolean, val type: OsCorrectionType?, val kde: Boolean = false) : OsCorrection
}

internal fun OsCorrection.wholeAppOffered(): Boolean = when (this) {
    OsCorrection.None, OsCorrection.Unknown -> true
    is OsCorrection.Known -> !on && kde
}

@Composable
internal expect fun systemColorCorrection(): OsCorrection

@Composable
internal expect fun rememberOpenSystemColorCorrection(): () -> Boolean
