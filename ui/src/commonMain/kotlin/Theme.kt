package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val TybaDark = darkColorScheme(
    primary = Color(0xFFB9ADFF),
    onPrimary = Color(0xFF26186E),
    primaryContainer = Color(0xFF3E2FA0),
    onPrimaryContainer = Color(0xFFE5DFFF),
    secondary = Color(0xFFC9C3DC),
    onSecondary = Color(0xFF312D42),
    secondaryContainer = Color(0xFF353048),
    onSecondaryContainer = Color(0xFFE5DFF9),
    tertiary = Color(0xFFFFB1C8),
    onTertiary = Color(0xFF5E1133),
    background = Color(0xFF0E0D13),
    onBackground = Color(0xFFE6E1EC),
    surface = Color(0xFF0E0D13),
    onSurface = Color(0xFFE6E1EC),
    surfaceVariant = Color(0xFF2A2734),
    onSurfaceVariant = Color(0xFFC9C4D6),
    surfaceTint = Color(0xFFB9ADFF),
    surfaceContainerLowest = Color(0xFF09080D),
    surfaceContainerLow = Color(0xFF15141B),
    surfaceContainer = Color(0xFF1A1820),
    surfaceContainerHigh = Color(0xFF24222B),
    surfaceContainerHighest = Color(0xFF2F2C37),
    surfaceBright = Color(0xFF34313C),
    surfaceDim = Color(0xFF0E0D13),
    outline = Color(0xFF938EA0),
    outlineVariant = Color(0xFF47444F),
)

@Composable
fun TybaTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = TybaDark, content = content)
