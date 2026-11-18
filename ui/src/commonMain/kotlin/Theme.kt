package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// why: content sits on `surface`; the chrome (app bar, rail, bottom bar) is `surfaceContainer`, and `background` is the darker well behind both
private val TybaDark = darkColorScheme(
    primary = Color(0xFFB9ADFF),
    onPrimary = Color(0xFF26186E),
    primaryContainer = Color(0xFF3E2FA0),
    onPrimaryContainer = Color(0xFFE5DFFF),
    secondary = Color(0xFFC9C3DC),
    onSecondary = Color(0xFF312D42),
    secondaryContainer = Color(0xFF3A3552),
    onSecondaryContainer = Color(0xFFE5DFF9),
    tertiary = Color(0xFFFFB1C8),
    onTertiary = Color(0xFF5E1133),
    tertiaryContainer = Color(0xFF6E2748),
    onTertiaryContainer = Color(0xFFFFD9E3),
    error = Color(0xFFFFB3B9),
    onError = Color(0xFF5C1322),
    errorContainer = Color(0xFF7A2A39),
    onErrorContainer = Color(0xFFFFDADD),
    background = Color(0xFF0B0A10),
    onBackground = Color(0xFFE6E1EC),
    surface = Color(0xFF121118),
    onSurface = Color(0xFFE6E1EC),
    surfaceVariant = Color(0xFF2A2734),
    onSurfaceVariant = Color(0xFFC9C4D6),
    surfaceTint = Color(0xFFB9ADFF),
    surfaceContainerLowest = Color(0xFF09080D),
    surfaceContainerLow = Color(0xFF17161E),
    surfaceContainer = Color(0xFF1C1A24),
    surfaceContainerHigh = Color(0xFF26242F),
    surfaceContainerHighest = Color(0xFF312E3B),
    surfaceBright = Color(0xFF383541),
    surfaceDim = Color(0xFF0B0A10),
    outline = Color(0xFF938EA0),
    outlineVariant = Color(0xFF47444F),
    scrim = Color.Black,
)

// why: light containers with black text so tonal and filled buttons stand out from the black page without needing a border (grill 2)
internal val TybaHighContrast = darkColorScheme(
    primary = Color(0xFFD4CCFF),
    onPrimary = Color.Black,
    primaryContainer = Color(0xFFD4CCFF),
    onPrimaryContainer = Color.Black,
    secondary = Color.White,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFFE6E6E6),
    onSecondaryContainer = Color.Black,
    tertiary = Color(0xFFFFC2D4),
    onTertiary = Color.Black,
    tertiaryContainer = Color(0xFFFFC2D4),
    onTertiaryContainer = Color.Black,
    error = Color(0xFFFFB4AB),
    onError = Color.Black,
    errorContainer = Color(0xFFFFB4AB),
    onErrorContainer = Color.Black,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1F1F1F),
    onSurfaceVariant = Color(0xFFE6E6E6),
    surfaceTint = Color(0xFFD4CCFF),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF121212),
    surfaceContainerHigh = Color(0xFF1A1A1A),
    surfaceContainerHighest = Color(0xFF242424),
    surfaceBright = Color(0xFF2E2E2E),
    surfaceDim = Color.Black,
    outline = Color.White,
    outlineVariant = Color(0xFFE0E0E0),
    inverseSurface = Color.White,
    inverseOnSurface = Color.Black,
    inversePrimary = Color(0xFF3E2FA0),
    scrim = Color.Black,
)

private val TybaTypography = Typography().run {
    copy(
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        titleSmall = titleSmall.copy(lineHeight = 20.sp, letterSpacing = 0.sp),
        labelSmall = labelSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp),
    )
}

private val TybaShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
    largeIncreased = RoundedCornerShape(20.dp),
    extraLargeIncreased = RoundedCornerShape(32.dp),
    extraExtraLarge = RoundedCornerShape(48.dp),
)

/** The one spacing scale; [gutter] is the distance from a screen edge to its content. */
internal object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val gutter = lg
}

internal object Sizes {
    val rowThumbnail = 128.dp // width; height follows 16:9
    val rowThumbnailMax = 240.dp // a media list's artwork grows with its column up to this
    val chapterThumbnail = 112.dp // width; height follows 16:9
    val avatar = 40.dp
    val avatarLarge = 80.dp
    val channelCell = 120.dp // minimum width of a cell in the channels grid
    val emptyIcon = 56.dp
    val progressBar = 3.dp
    val playlistCard = 300.dp // minimum width of a cell in the playlists grid
    val compactCard = 170.dp // below this a card drops its meta extras
    val largeCard = 600.dp // from this width a single-column card uses the larger type
    val singleCardMax = 960.dp
    val bannerMax = 720.dp
    val listMax = 960.dp // a list row never grows wider than this
    val listCardRow = 480.dp // from this column width a list row becomes a card
    val layoutDialog = 360.dp // the layout button's dialog
    val twoPane = 1100.dp // from this content width a screen splits into two panes (Library Queue, group editor)
    val sidePanel = 360.dp // the expanded player's side panel on wide windows
    val postColumn = 440.dp // minimum width of a column of community posts
    val formMax = 720.dp // settings and forms
    val settingsNav = 260.dp
    val sideNav = 240.dp // a desktop screen's side list (Library sections)
    val rail = 96.dp // why: wider than Material's 80dp so "Subscriptions" does not touch the edges
    val railWindow = 600.dp // from this window width the bottom bar becomes a rail
    val wideWindow = 840.dp // from this window width Settings is two-pane
    val textMax = 420.dp
    val topNavWindow = 1100.dp // why: below this the header's wordmark, four destinations and search no longer fit one row; the desktop build falls back to the rail
    val header = 64.dp
    val headerSearch = 360.dp
    val floatingPlayer = 360.dp
}

/** Behind text and badges drawn over artwork. */
internal val Scrim = Color(0xC7000000)
internal val OnScrim = Color.White
internal val LiveRed = Color(0xFFD7334A)

// why: white on LiveRed is under 7:1
internal val LiveBadge: Color @Composable get() = if (LocalAccessibility.current.highContrast) Color.Black else LiveRed

/** WCAG 2 contrast ratio, lighter over darker. */
internal fun contrastRatio(a: Color, b: Color): Double {
    val (hi, lo) = a.luminance().toDouble().let { x -> b.luminance().toDouble().let { y -> maxOf(x, y) to minOf(x, y) } }
    return (hi + 0.05) / (lo + 0.05)
}

// why: grill 3, reduced motion means no transitions at all, not a softer spring
private object NoMotion : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

@Composable
internal fun TybaTheme(accessibility: Accessibility = Accessibility(), content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalAccessibility provides accessibility) {
        MaterialExpressiveTheme(if (accessibility.highContrast) TybaHighContrast else TybaDark, if (accessibility.reduceMotion) NoMotion else MotionScheme.expressive(), TybaShapes, TybaTypography, content)
    }
