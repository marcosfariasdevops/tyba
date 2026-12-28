package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemeMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemePalette
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.LocalCoverColours

// why: content sits on `surface`; the chrome (app bar, rail, bottom bar) is `surfaceContainer`, and `background` is the darker well behind both
val TybaDark = darkColorScheme(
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

// why: same layering as TybaDark: content on `surface`, chrome on `surfaceContainer`, `background` the darker well
val TybaLight = lightColorScheme(
    primary = Color(0xFF5847C2),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE5DFFF),
    onPrimaryContainer = Color(0xFF1A0B66),
    secondary = Color(0xFF5E5A71),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE4DFF9),
    onSecondaryContainer = Color(0xFF1B1A2C),
    tertiary = Color(0xFF8E3A5C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD9E3),
    onTertiaryContainer = Color(0xFF3A0720),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFECE9F1),
    onBackground = Color(0xFF1C1B22),
    surface = Color(0xFFFDF9FF),
    onSurface = Color(0xFF1C1B22),
    surfaceVariant = Color(0xFFE6E1EF),
    onSurfaceVariant = Color(0xFF48454F),
    surfaceTint = Color(0xFF5847C2),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F4FC),
    surfaceContainer = Color(0xFFF2EEF7),
    surfaceContainerHigh = Color(0xFFECE8F1),
    surfaceContainerHighest = Color(0xFFE6E2EB),
    surfaceBright = Color(0xFFFDF9FF),
    surfaceDim = Color(0xFFDDD9E2),
    outline = Color(0xFF79757F),
    outlineVariant = Color(0xFFCAC4D0),
    inverseSurface = Color(0xFF313036),
    inverseOnSurface = Color(0xFFF4EFF7),
    inversePrimary = Color(0xFFB9ADFF),
    scrim = Color(0xFF000000),
)

private val Yellow = Color(0xFFFFE500)

// why: yellow on black, a common low-vision preference (grill 3); light containers with black text so buttons stand out without borders
val TybaHighContrast = darkColorScheme(
    primary = Yellow,
    onPrimary = Color.Black,
    primaryContainer = Yellow,
    onPrimaryContainer = Color.Black,
    secondary = Color.White,
    onSecondary = Color.Black,
    secondaryContainer = Yellow,
    onSecondaryContainer = Color.Black,
    tertiary = Yellow,
    onTertiary = Color.Black,
    tertiaryContainer = Yellow,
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
    surfaceTint = Yellow,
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
    inversePrimary = Color(0xFF5C5300),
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
object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val gutter = lg
}

/**
 * Material's duration and easing tokens (https://m3.material.io/styles/motion/easing-and-duration/tokens-specs), for motion a
 * [MotionScheme] spring cannot express: keyframes, infinite repeats and a screen's cross-fade. Everything else takes the theme's motionScheme.
 */
object Motion {
    const val SHORT4 = 200
    const val MEDIUM2 = 300
    const val LONG1 = 450
    const val LONG2 = 500
    const val LONG4 = 600
    const val EXTRA_LONG2 = 800
    const val EXTRA_LONG3 = 900
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
}

object Sizes {
    val touchTarget = 48.dp
    val rowThumbnail = 128.dp // width; height follows 16:9
    val rowThumbnailMax = 240.dp // a media list's artwork grows with its column up to this
    val chapterThumbnail = 112.dp // width; height follows 16:9
    val avatar = 40.dp
    val avatarLarge = 80.dp
    val emptyIcon = 56.dp
    val progressBar = 3.dp
    val playlistCard = 300.dp // minimum width of a cell in the playlists grid
    val bookmarkItemCard = 340.dp // minimum width of a cell in a channel's bookmarks grid
    val compactCard = 170.dp // below this a card drops its meta extras
    val singleCardMax = 960.dp
    val bannerMax = 720.dp
    val listMax = 960.dp // a list row never grows wider than this
    val menuMax = 360.dp // a dropdown taller than this scrolls
    val sidePanel = 360.dp // a supporting pane beside the main one (the player's panel, the Feed's View pane)
    val sidePanelMax = 640.dp // the widest the player's side panel is dragged to
    val playerColumnMax = 1000.dp // the details and comments under the video
    val postColumn = 440.dp // minimum width of a column of community posts
    val formMax = 720.dp // settings and forms
    val listGutter = Spacing.lg // the free end margin of a side list, where its scrollbar stands
    val settingsNav = 360.dp // the category list pane of two-pane Settings, wide enough for its search bar and a line on what a category holds
    val sideNav = 320.dp // a desktop screen's side list (Library sections)
    val textMax = 420.dp
    val floatingPlayer = 360.dp
    val snackbarMax = 600.dp // why: Material's widest snackbar, which the mini-player's lift assumes
}

val Scrim = Color(0xC7000000)
val OnScrim = Color.White

/** WCAG 2 contrast ratio, lighter over darker. */
fun contrastRatio(a: Color, b: Color): Double {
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

/** What the OS offers: [dark] is its light/dark preference (null = none, which means dark), [dynamic] builds its colours for a given darkness (null = none). */
class SystemTheme(val dark: Boolean? = null, val dynamic: ((dark: Boolean) -> ColorScheme)? = null) {
    companion object {
        val NONE = SystemTheme()
    }
}

/** The [SystemTheme] the app follows, for what shows a theme other than the one in use (Settings' previews). */
val LocalSystemTheme = staticCompositionLocalOf { SystemTheme.NONE }

fun themeColors(palette: ThemePalette, mode: ThemeMode, system: SystemTheme): ColorScheme {
    val dark = when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> system.dark ?: true
    }
    val dynamic = system.dynamic
    return if (palette == ThemePalette.DYNAMIC && dynamic != null) {
        dynamic(dark)
    } else if (dark) {
        TybaDark
    } else {
        TybaLight
    }
}

// why: TonalSpot is what Android 12+ uses for wallpaper colours, so the two platforms look alike
fun seedScheme(seed: Color, dark: Boolean): ColorScheme = dynamicColorScheme(seedColor = seed, isDark = dark, isAmoled = false, style = PaletteStyle.TonalSpot)

@Composable
fun TybaTheme(accessibility: Accessibility = Accessibility(), colors: ColorScheme = TybaDark, coverColours: Boolean = true, content: @Composable () -> Unit) = CompositionLocalProvider(LocalAccessibility provides accessibility, LocalCoverColours provides coverColours) {
    val corrected = remember(colors, accessibility.correction, accessibility.correctionIntensity) {
        accessibility.matrix?.let(colors::corrected) ?: colors
    }
    MaterialExpressiveTheme(if (accessibility.highContrast) TybaHighContrast else corrected, if (accessibility.reduceMotion) NoMotion else MotionScheme.expressive(), TybaShapes, TybaTypography, content)
}
