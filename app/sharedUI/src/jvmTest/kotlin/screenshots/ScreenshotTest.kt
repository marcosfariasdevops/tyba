package io.gitlab.marcosfariasdev.tyba.sharedui.screenshots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.request.ImageRequest
import com.github.takahirom.roborazzi.RoborazziOptions
import io.github.takahirom.roborazzi.captureRoboImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReleaseKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_choose_all
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemeMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemeModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemePalette
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemePalettePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.autoloadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ChannelCacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedStart
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedStartPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AiSubtitles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentThreads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitleAppearance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Track
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.controlState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramChannelDetails
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramCodeWay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramContent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramPick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramRefusal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramStep
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DEVICE_PROVIDER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelPair
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.GROUP_FACET
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedViewRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewFacet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewSurface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.FakeSpeechRecognizer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.FakeVoiceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.FakeVoiceRecorder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.SpeechRecognizer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceRecorder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.TestApp
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.book.BookReaderScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DesktopUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DeviceNeeds
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.StartSectionPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaDark
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaLight
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaTheme
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailModel
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailPage
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.richDetail
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.rows
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.sparseDetail
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.BackgroundLimit
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.BackgroundReach
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.LocalBackgroundReach
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.Polarity
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.pickFilter
import io.gitlab.marcosfariasdev.tyba.sharedui.fixtureOf
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.testMediaLinkViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.FirstRunEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.FirstRunFlow
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.FirstRunStep
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.FirstRunSteps
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.OnDeviceScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.PressedInstalls
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.SourcesScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.SourcesViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.homeServer
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.liveChannel
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.officialFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.openBooks
import io.gitlab.marcosfariasdev.tyba.sharedui.player.AudioPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.player.AudioPlayerEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.player.CommentLinks
import io.gitlab.marcosfariasdev.tyba.sharedui.player.CommentsBelow
import io.gitlab.marcosfariasdev.tyba.sharedui.player.HudPanel
import io.gitlab.marcosfariasdev.tyba.sharedui.player.HudPanels
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalSubtitleTranslator
import io.gitlab.marcosfariasdev.tyba.sharedui.player.OpenVideoDetails
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerActionsTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerDrawerTab
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerOptionGroups
import io.gitlab.marcosfariasdev.tyba.sharedui.player.SubtitleStyle
import io.gitlab.marcosfariasdev.tyba.sharedui.player.TrackLists
import io.gitlab.marcosfariasdev.tyba.sharedui.player.emptyQueue
import io.gitlab.marcosfariasdev.tyba.sharedui.player.rememberCommentLanguage
import io.gitlab.marcosfariasdev.tyba.sharedui.player.richPlaying
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.InfoWork
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderInfoDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderInfoEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.infoChapter
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.infoSeries
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.readerDetail
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.RemotePlaylistScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.testRemotePlaylistViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_browse
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_library
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_device_note_ready
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_device_note_running
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_device_translation_ready
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_add_from
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_match_episodes
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_source_add
import io.gitlab.marcosfariasdev.tyba.sharedui.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.series.testSeriesViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.KindOfTextScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSearchResults
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.testChannelViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.telegram.ChannelRowUi
import io.gitlab.marcosfariasdev.tyba.sharedui.telegram.SignInWay
import io.gitlab.marcosfariasdev.tyba.sharedui.telegram.TelegramChannelsEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.telegram.TelegramChannelsPage
import io.gitlab.marcosfariasdev.tyba.sharedui.telegram.TelegramChannelsUiState
import io.gitlab.marcosfariasdev.tyba.sharedui.telegram.TelegramContentPage
import io.gitlab.marcosfariasdev.tyba.sharedui.telegram.TelegramEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.telegram.TelegramForm
import io.gitlab.marcosfariasdev.tyba.sharedui.telegram.TelegramPage
import io.gitlab.marcosfariasdev.tyba.sharedui.telegram.TelegramUiState
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.testLinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.Showcase
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.Thumbs
import io.gitlab.marcosfariasdev.tyba.testing.plus
import io.gitlab.marcosfariasdev.tyba.testing.publish
import io.gitlab.marcosfariasdev.tyba.testing.upcomingShowcase
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_changelog
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_device
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_subtitles
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_translate
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_what
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_view
import io.gitlab.marcosfariasdev.tyba.uicore.resources.layout_list
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_settings
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_subscriptions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_doh_filter
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_screen_layouts
import io.gitlab.marcosfariasdev.tyba.uicore.resources.title_language_show_original
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_manage
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_source_actions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okio.Buffer
import okio.ByteString.Companion.toByteString
import okio.Path.Companion.toOkioPath
import org.jetbrains.compose.resources.getString
import org.koin.dsl.module
import java.io.File
import java.nio.file.Files
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** The larger font every light scene is also laid out at. */
private const val LARGE_FONT = 1.5f

/** The language of a run that only checks the layout, on a phone, since a translation's words are longer than the goldens' English ones. */
private val layoutLanguage = System.getProperty("layout.language")

private const val NOW = 1_760_000_000_000L

// why: the showcase's source, and just refreshed (these chapters come hours apart, so an older stamp would make the startup refresh find them due) and no "needs an extension" notice shows over the comics shots
private const val COMICS_SOURCE = "fake-tube"
private const val MUSIC_SOURCE = "harbor.songs"

private enum class Width(val label: String, val dp: Int, val height: Int, val desktop: Boolean) {
    COMPACT("compact", 411, 891, false),
    MEDIUM("medium", 840, 1100, false),
    EXPANDED("expanded", 1440, 900, true),
}

// why: ADR 0015 goldens in src/jvmTest/screenshots/golden; `./gradlew :app:sharedUI:verifyScreenshots` compares, `:app:sharedUI:recordScreenshots` rewrites.
@OptIn(ExperimentalTestApi::class)
class ScreenshotTest {
    init {
        layoutLanguage?.let { Locale.setDefault(Locale.forLanguageTag(it)) }
    }

    private val fontScale = mutableFloatStateOf(1f)

    // why: a test draws several scenes, and one run should name the problems of all of them
    private val layoutFound = mutableListOf<String>()
    private val golden = File(checkNotNull(System.getProperty("screenshots.dir")) { "run through :app:sharedUI:verifyScreenshots" })
    private val work = Files.createTempDirectory("screenshots").toFile()

    // why: a thumbnail that a request decoded at its own size, and not from the warmed cache, differs in the anti-aliased edges of a few cards; a moved or missing element changes far more than 1% of the pixels
    private val tolerance = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))

    private fun s(r: org.jetbrains.compose.resources.StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    private fun ComposeUiTest.open(label: String, description: Boolean = false) {
        val matcher = if (description) hasContentDescription(label) else hasText(label)
        // why: a bar draws its buttons once the settings are read, off the main thread
        waitUntil(timeoutMillis = 10_000) { onAllNodes(matcher and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(matcher and hasClickAction()).onFirst().performClick()
        waitForIdle()
    }

    // why: decodes every thumbnail into the loader's memory cache, whose hits draw at once and without the cross-fade
    @OptIn(DelicateCoilApi::class)
    private fun warmThumbnails(thumbs: Thumbs) = runBlocking {
        val loader = SingletonImageLoader.get(PlatformContext.INSTANCE)
        (0 until 8).flatMap { listOf(thumbs.thumb(it), thumbs.square(it)) }.forEach { loader.execute(ImageRequest.Builder(PlatformContext.INSTANCE).data(it).build()) }
    }

    // why: the compare image of a failed run needs a download, and a screen that differs only now and then is gone by the next run
    private fun ComposeUiTest.compareToGolden(name: String, darkOnly: Boolean = false) {
        if (layoutLanguage != null) return checkLayout(name, LayoutRules.ALL)
        val file = File(golden, name)
        try {
            onAllNodes(isRoot()).onFirst().captureRoboImage(file.path, tolerance)
        } catch (e: AssertionError) {
            throw AssertionError("${e.message}\n${differenceTo(file)}\nOn the screen: ${textsOnScreen()}", e)
        }
        checkLayout(name, LayoutRules.ALL)
        // why: a theme changes no layout, so one theme of a scene is laid out again: the light one, or the dark one of a scene that has no other
        if ("-light-" in name || darkOnly) {
            fontScale.floatValue = LARGE_FONT
            waitForIdle()
            checkLayout("$name at font $LARGE_FONT", LayoutRules.LARGE_FONT)
        }
    }

    private fun ComposeUiTest.checkLayout(scene: String, rules: LayoutRules) {
        layoutProblems(rules).forEach { layoutFound.add("$scene: $it") }
    }

    @AfterTest
    fun layoutHolds() = assertTrue(layoutFound.isEmpty(), "Layout problems:\n${layoutFound.joinToString("\n")}")

    /** Whether this run lays the scene out: a layout-only run takes the phone's light one, or its dark one for a [darkOnly] scene. */
    private fun runs(width: Width, dark: Boolean, darkOnly: Boolean = false) = layoutLanguage == null || (width == Width.COMPACT && (!dark || darkOnly))

    private fun density() = Density(1f, fontScale.floatValue)

    private fun ComposeUiTest.differenceTo(file: File): String {
        val shot = onAllNodes(isRoot()).onFirst().captureToImage().toPixelMap()
        val kept = ImageIO.read(file) ?: return "No golden to compare to."
        if (kept.width != shot.width || kept.height != shot.height) return "It is ${shot.width} x ${shot.height}, the golden ${kept.width} x ${kept.height}."
        val changed = (0 until shot.height).flatMap { y -> (0 until shot.width).filter { x -> shot[x, y].toArgb() != kept.getRGB(x, y) }.map { x -> x to y } }
        if (changed.isEmpty()) return "A second look finds no difference."
        val (xs, ys) = changed.unzip()
        return "${changed.size} of ${shot.width * shot.height} pixels differ, within (${xs.min()}, ${ys.min()}) to (${xs.max()}, ${ys.max()})."
    }

    private fun ComposeUiTest.textsOnScreen(): String = onAllNodes(hasAnyText).fetchSemanticsNodes().joinToString(" | ") { node ->
        val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        texts.joinToString(" ")
    }

    private val hasAnyText = SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) or SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)

    private var focus: FocusManager? = null

    // why: a focused search field blinks its caret on the animation clock, so no two frames match
    private fun ComposeUiTest.settle(what: String = "") = settle(what, 12.seconds) { focus?.clearFocus(force = true) }

    private fun shot(width: Width, dark: Boolean, name: String, seedMore: suspend (TestGraph, Thumbs) -> Unit = { _, _ -> }, dp: Int = width.dp, darkOnly: Boolean = false, steps: ComposeUiTest.() -> Unit = {}) {
        if (!runs(width, dark, darkOnly)) return
        fontScale.floatValue = 1f
        val thumbs = Thumbs(File(work, "thumbs"))
        val showcase = Showcase(thumbs, now = NOW)
        val db = testDatabase()
        val fixture = testFixture(db) { d, _ -> TestGraph(d, clock = { NOW }, cacheDir = work.toOkioPath()) }
        runBlocking {
            fixture.seed(showcase.subscriptions + showcase.feed + showcase.playlists + showcase.history)
            seedMore(fixture.graph, thumbs)
            fixture.graph.prefs.set(ThemePalettePref, ThemePalette.TYBA)
            fixture.graph.prefs.set(ThemeModePref, if (dark) ThemeMode.DARK else ThemeMode.LIGHT)
        }
        runDesktopComposeUiTest(dp, width.height) {
            val graph: TestGraph = fixture.graph
            setContent {
                CompositionLocalProvider(LocalDensity provides density()) {
                    focus = LocalFocusManager.current
                    TestApp(graph, testPlayerUi(graph), desktop = if (width.desktop) DesktopUi() else null)
                }
            }
            waitForIdle()
            warmThumbnails(thumbs)
            steps()
            settle("$name ${width.label} dark=$dark")
            compareToGolden("${width.label}-${if (dark) "dark" else "light"}-$name.png", darkOnly)
        }
        runBlocking { fixture.close() }
    }

    private fun every(name: String, seedMore: suspend (TestGraph, Thumbs) -> Unit = { _, _ -> }, steps: ComposeUiTest.() -> Unit = {}) = Width.entries.forEach { w -> listOf(false, true).forEach { shot(w, it, name, seedMore, steps = steps) } }

    // why: the showcase feed holds no comics (its comics sit in History and Downloads), so these shots follow three series with a read and unread chapters each; the other screens keep the showcase as it is
    private suspend fun seedComics(graph: TestGraph, thumbs: Thumbs) {
        val db = graph.db
        val series = listOf(Triple("cm1", "Fixture Comic", 5), Triple("cm2", "Fixture Webtoon", 3), Triple("cm3", "Night Shift", 1))
        series.forEach { (id, name, cover) -> db.subscriptions().upsert(Subscription(COMICS_SOURCE, id, name, avatar = thumbs.thumb(cover), addedAtMillis = NOW - 30 * 3_600_000L, lastRefreshMillis = NOW, kind = SubscriptionKind.SERIES)) }
        val chapters = series.flatMapIndexed { s, (id, name, cover) ->
            (1..4 + s).map { n ->
                val at = NOW - ((s * 7 + (5 - n)) * 3L + 1) * 3_600_000L
                FeedItem(
                    COMICS_SOURCE, "$id-c$n", id, name, ContentType.COMIC, "Chapter $n", "https://fake-tube.example.com/comic/$id/$n",
                    thumbnail = thumbs.thumb(cover), publishedAtMillis = at, fetchedAtMillis = at, entry = EntryRef(id, name, "v1", 1, n.toDouble()),
                )
            }
        }
        db.feed().upsertAll(chapters)
        // why: the first chapters of each series are read to the end (one, two and three of them), so the cards count and continue from the rest
        chapters.filter { it.entry?.number?.let { n -> n <= 1 + (it.creatorId.last() - '1') } == true }.forEach { graph.history.recordProgress(it.toPlayItem(), 24, 24, live = false) }
    }

    // why: the showcase's music items carry no release kind, so this shot gives them one (the other screens keep the showcase as it is)
    private suspend fun seedMusic(graph: TestGraph, thumbs: Thumbs) {
        val kinds = listOf(ReleaseKind.ALBUM, ReleaseKind.SINGLE, ReleaseKind.TRACK, ReleaseKind.EP)
        graph.db.feed().upsertAll(Showcase(thumbs, now = NOW).items.filter { it.type == ContentType.MUSIC }.mapIndexed { n, it -> it.copy(releaseKind = kinds[n % kinds.size]) })
    }

    @Test fun feed() = every("feed")

    // why: the showcase follows several families, so Automatic keeps the shared grid and only a Feed set to open on Comics or Music draws their own layouts
    private suspend fun startOnComics(graph: TestGraph, thumbs: Thumbs) {
        seedComics(graph, thumbs)
        graph.prefs.set(FeedStartPref, FeedStart.COMICS)
    }

    private suspend fun startOnMusic(graph: TestGraph, thumbs: Thumbs) {
        seedMusic(graph, thumbs)
        graph.prefs.set(FeedStartPref, FeedStart.MUSIC)
    }

    private fun ComposeUiTest.clickTag(tag: String) {
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    @Test fun feedComics() = every("feed-comics", seedMore = ::startOnComics)

    /** The Comics chip gives the list the Comics layout. */
    @Test fun feedMediaComics() = every("feed-media-comics", seedMore = ::seedComics) { pickFamily("COMICS") }

    @Test fun feedComicsList() = every("feed-comics-list", seedMore = ::startOnComics) {
        clickTag("feed-filter-action")
        clickTag("feed-layout-list")
        clickTag("feed-filter-apply")
    }

    @Test fun feedMusic() = every("feed-music", seedMore = ::startOnMusic)

    /** One follow of each family with new entries, on top of the showcase's videos, lives, music and podcasts. */
    private suspend fun seedFamilies(graph: TestGraph, thumbs: Thumbs) {
        val hour = 3_600_000L
        val show = publisher("fm-show", "Harbor Lights", thumbs.thumb(6)).copy(kind = SubscriptionKind.SERIES)
        val anime = publisher("fm-anime", "Paper Moon Station", thumbs.thumb(2)).copy(kind = SubscriptionKind.SERIES)
        val comic = publisher("fm-comic", "Lantern Street", thumbs.thumb(5)).copy(kind = SubscriptionKind.SERIES)
        val podcast = publisher("fm-podcast", "Slow Software Stories", thumbs.square(4))
        val books = publisher("fm-books", "Fixture Press", thumbs.square(0))
        val audiobooks = publisher("fm-audiobooks", "The Reading Room", thumbs.square(7))
        graph.db.subscriptions().insertIgnore(listOf(show, anime, comic, podcast, books, audiobooks))
        fun upload(follow: Subscription, n: Int, type: ContentType, title: String, thumb: String, hoursAgo: Int, entry: EntryRef? = null) = FeedItem(
            follow.source, "${follow.creatorId}-$n", follow.creatorId, follow.name, type, title, "https://fake-tube.example.com/${follow.creatorId}/$n", thumbnail = thumb,
            durationSeconds = if (type == ContentType.COMIC || type == ContentType.BOOK) null else 1_500L * n, publishedAtMillis = NOW - hoursAgo * hour, fetchedAtMillis = NOW - hoursAgo * hour, entry = entry,
        )
        fun entry(follow: Subscription, n: Int) = EntryRef(follow.creatorId, follow.name, "s1", 1, n.toDouble())

        // why: the busy showcase groups a work's entries by refresh round, so the show's three episodes arrive in one and make a group
        fun episode(n: Int) = upload(show, n, ContentType.VIDEO, "Episode $n: the long way to the pier", thumbs.thumb(n), 8 - 2 * n, entry(show, n)).copy(fetchedAtMillis = NOW - 2 * hour)
        graph.publish(
            (1..3).map { n -> episode(n) } +
                upload(anime, 1, ContentType.VIDEO, "Episode 1: a ticket for two", thumbs.thumb(3), 1, entry(anime, 1)) +
                upload(comic, 1, ContentType.COMIC, "Chapter 1", thumbs.thumb(5), 1, entry(comic, 1)) +
                (1..2).map { n -> upload(podcast, n, ContentType.PODCAST, "Story $n: the release that would not end", thumbs.square(4), 5 * n) } +
                (1..3).map { n -> upload(books, n, ContentType.BOOK, "A Field Guide to Fixtures, volume $n", thumbs.thumb(n + 2), 1 + 3 * n) } +
                (1..3).map { n -> upload(audiobooks, n, ContentType.AUDIOBOOK, "The Keeper of Tests, part $n", thumbs.square(n + 4), 2 + 3 * n) },
        )
    }

    // why: on a phone the later families wait in the row's More menu
    private fun ComposeUiTest.pickFamily(family: String) {
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("feed-media-more").fetchSemanticsNodes().isNotEmpty() || onAllNodesWithTag("feed-media-$family").fetchSemanticsNodes().isNotEmpty() }
        if (onAllNodesWithTag("feed-media-$family").fetchSemanticsNodes().isEmpty()) clickTag("feed-media-more")
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("feed-media-$family").fetchSemanticsNodes().isNotEmpty() }
        clickTag("feed-media-$family")
    }

    /** Every family in one list: the row's overflow, and each family's artwork shape and name. */
    @Test fun feedFamilies() = everyClass("feed-families", ::seedFamilies) { waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("feed-media-SERIES").fetchSemanticsNodes().isNotEmpty() || onAllNodesWithTag("feed-media-more").fetchSemanticsNodes().isNotEmpty() } }

    @Test fun feedFamiliesMore() = listOf(false, true).forEach { shot(Width.MEDIUM, it, "feed-families-more", ::seedFamilies, 700) { clickTag("feed-media-more") } }

    @Test fun feedMediaSeries() = everyClass("feed-media-series", ::seedFamilies) { pickFamily("SERIES") }

    @Test fun feedMediaPodcasts() = everyClass("feed-media-podcasts", ::seedFamilies) { pickFamily("PODCASTS") }

    @Test fun feedMediaBooks() = everyClass("feed-media-books", ::seedFamilies) { pickFamily("BOOKS") }

    @Test fun feedMediaAudiobooks() = everyClass("feed-media-audiobooks", ::seedFamilies) { pickFamily("AUDIOBOOKS") }

    /** The Inbox names each group's family beside its count. */
    @Test fun feedInboxFamilies() = everyClass("feed-inbox-families", ::seedFamilies) { clickTag("feed-mode-inbox") }

    // why: the Feed's highlights row (docs/ui.md) needs drowned subscriptions, and the start-up round rewrites every upload gap from the items, so each channel
    // here has items at the cadence its gap says: two hourly channels bury a weekly one, and a comic series is drowned by its volume alone
    private suspend fun seedDrowned(graph: TestGraph, thumbs: Thumbs) {
        val db = graph.db
        val hour = 3_600_000L
        val day = 24 * hour
        fun item(creator: String, name: String, type: ContentType, n: Int, at: Long, thumb: String) = FeedItem("fake-tube", "$creator-$n", creator, name, type, "$name $n", "https://example.com/fake-tube/$creator/$n", thumb, publishedAtMillis = at, fetchedAtMillis = at)
        db.subscriptions().insertIgnore(
            listOf(
                Subscription("fake-tube", "hl-busy-1", "Daily Build Log", addedAtMillis = NOW - 30 * day, lastRefreshMillis = NOW - hour, uploadGapMillis = hour),
                Subscription("fake-tube", "hl-busy-2", "Hourly Shorts Digest", addedAtMillis = NOW - 30 * day, lastRefreshMillis = NOW - hour, uploadGapMillis = hour),
                Subscription("fake-tube", "hl-weekly", "Weekly Workshop", addedAtMillis = NOW - 30 * day, lastRefreshMillis = NOW - hour, uploadGapMillis = 7 * day),
                Subscription("fake-tube", "hl-comic", "Lantern Street", addedAtMillis = NOW - 30 * day, lastRefreshMillis = NOW - hour, uploadGapMillis = 30 * day, kind = SubscriptionKind.SERIES),
            ),
        )
        graph.publish(
            (0 until 24).flatMap { h -> listOf(item("hl-busy-1", "Daily Build Log", ContentType.VIDEO, h, NOW - (h + 1) * hour, thumbs.thumb(h)), item("hl-busy-2", "Hourly Shorts Digest", ContentType.VIDEO, h, NOW - (h + 1) * hour, thumbs.thumb(h + 3))) } +
                (0 until 4).map { k -> item("hl-weekly", "Weekly Workshop", ContentType.VIDEO, k, NOW - 2 * day - k * 7 * day, thumbs.thumb(k + 1)) } +
                (0 until 3).map { k -> item("hl-comic", "Lantern Street", ContentType.COMIC, k, NOW - 3 * day - k * 30 * day, thumbs.thumb(k + 4)) },
        )
    }

    @Test fun feedHighlights() = Width.entries.forEach { w ->
        listOf(false, true).forEach { dark ->
            // why: the medium shots are 840 dp wide, which is already the expanded width class, so the medium shot here is 700 dp, inside the medium class
            shot(w, dark, "feed-highlights", ::seedDrowned, if (w == Width.MEDIUM) 700 else w.dp) {
                // why: the row (below expanded) or the pane (expanded) waits for the start-up round to end and for the unseen items to be read
                val surface = if (w == Width.EXPANDED) "feed-highlights-pane" else "feed-highlights"
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(surface).fetchSemanticsNodes().isNotEmpty() }
            }
        }
    }

    private fun publisher(id: String, name: String, avatar: String) = Subscription("fake-tube", id, name, avatar = avatar, addedAtMillis = NOW - 30 * 86_400_000L, lastRefreshMillis = NOW)

    private fun pending(follow: Subscription, id: String, type: ContentType, title: String, thumb: String, at: Long, entry: EntryRef? = null) = InboxEvent(
        source = follow.source,
        itemId = id,
        creatorId = follow.creatorId,
        creatorName = follow.name,
        type = type,
        title = title,
        url = "https://fake-tube.example.com/$id",
        thumbnail = thumb,
        publishedAtMillis = at,
        entry = entry,
        entryKey = "${follow.source}:$id",
        subSource = follow.source,
        subCreatorId = follow.creatorId,
        generation = 0,
        firstSeenAtMillis = at,
        discovery = InboxDiscovery.DATED,
    )

    private suspend fun seedInbox(graph: TestGraph, thumbs: Thumbs) {
        val hour = 3_600_000L
        val videos = publisher("ib-videos", "Daily Build Log", thumbs.square(1))
        val series = publisher("ib-series", "Lantern Street", thumbs.thumb(5)).copy(kind = SubscriptionKind.SERIES)
        val music = publisher("ib-music", "The Fixture Quartet", thumbs.square(3))
        val podcast = publisher("ib-podcast", "A Very Long Podcast Name That Does Not Fit On One Line Of A Phone", thumbs.square(4))
        val follows = listOf(videos, series, music, podcast)
        graph.db.subscriptions().insertIgnore(follows)
        graph.db.followStates().upsertAll(follows.map { FollowState(it.source, it.creatorId, baselineComplete = true, baselineAtMillis = NOW - 30 * 24 * hour) })
        graph.db.inbox().insertIgnore(
            (1..3).map { n -> pending(videos, "ib-v$n", ContentType.VIDEO, "Building the workshop, part $n", thumbs.thumb(n), NOW - n * hour) } +
                (1..4).map { n -> pending(series, "ib-c$n", ContentType.COMIC, "Chapter $n", thumbs.thumb(5), NOW - (30 - n) * hour, EntryRef("ib-series", "Lantern Street", "v1", 1, n.toDouble())) } +
                pending(music, "ib-m1", ContentType.MUSIC, "Four Tests and a Mock", thumbs.square(3), NOW - 50 * hour) +
                (1..2).map { n -> pending(podcast, "ib-p$n", ContentType.PODCAST, "Episode $n", thumbs.square(4), NOW - (70 + n) * hour) },
        )
    }

    // why: the medium shots are 840 dp wide, which is already the expanded width class, so these medium shots are 700 dp, inside the medium class
    private fun everyClass(name: String, seedMore: suspend (TestGraph, Thumbs) -> Unit = { _, _ -> }, steps: ComposeUiTest.() -> Unit) = Width.entries.forEach { w -> listOf(false, true).forEach { shot(w, it, name, seedMore, if (w == Width.MEDIUM) 700 else w.dp, steps = steps) } }

    @Test fun feedInbox() = everyClass("feed-inbox", ::seedInbox) {
        clickTag("feed-mode-inbox")
        clickTag("feed-inbox-more-publisher/fake-tube/ib-videos")
    }

    // why: the media chips come from the feed's items, and the showcase's feed holds no comic
    private suspend fun seedInboxAndComics(graph: TestGraph, thumbs: Thumbs) {
        seedInbox(graph, thumbs)
        seedComics(graph, thumbs)
    }

    /** The Comics chip narrows the Inbox, so the act on all of it names the scope; the work's menu is open over it. */
    @Test fun feedInboxFiltered() = everyClass("feed-inbox-filtered", ::seedInboxAndComics) {
        clickTag("feed-mode-inbox")
        pickFamily("COMICS")
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("feed-inbox-group-publisher/fake-tube/ib-videos").fetchSemanticsNodes().isEmpty() }
        val menu = "feed-inbox-menu-series/fake-tube/ib-series"
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(menu, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(menu, useUnmergedTree = true).performClick()
        waitForIdle()
    }

    @Test fun feedInboxOlderThan() = everyClass("feed-inbox-older-than", ::seedInbox) {
        clickTag("feed-mode-inbox")
        clickTag("feed-inbox-older-than")
    }

    /** A card of Also new opened the Inbox on its one drowned channel. */
    @Test fun feedInboxHighlight() = everyClass("feed-inbox-highlight", ::seedDrowned) {
        val card = "feed-highlight-work-fake-tube-hl-weekly"
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(card).fetchSemanticsNodes().isNotEmpty() }
        clickTag(card)
        clickTag("feed-inbox-more-publisher/fake-tube/hl-weekly")
    }

    /** Upcoming's list: the days ahead with the release picked beside them, or on a sheet. */
    private suspend fun seedUpcoming(graph: TestGraph, thumbs: Thumbs) = fixtureOf(graph).seed(upcomingShowcase(thumbs, NOW))

    @Test fun upcomingList() = everyClass("upcoming-list", ::seedUpcoming) {
        clickTag("feed-mode-upcoming")
        waitForTag("upcoming-agenda")
    }

    @Test fun upcomingMonth() = everyClass("upcoming-month", ::seedUpcoming) {
        clickTag("feed-mode-upcoming")
        clickTag("upcoming-view-month")
        waitForTag("upcoming-legend")
    }

    // why: the wide pane has the details in the list's own shot
    @Test fun upcomingDetails() = listOf(false, true).forEach { dark ->
        shot(Width.COMPACT, dark, "upcoming-details", ::seedUpcoming) {
            clickTag("feed-mode-upcoming")
            clickTag("upcoming-expected-fake-tube/up-late/${localDateOf(NOW, systemTimeZone())}")
            waitForTag("upcoming-why")
        }
    }

    @Test fun upcomingFilters() = everyClass("upcoming-filters", ::seedUpcoming) {
        clickTag("feed-mode-upcoming")
        waitForTag("upcoming-agenda")
        clickTag("upcoming-filter-action")
        waitForTag("upcoming-filter-daily")
    }

    @Test fun feedInboxEmpty() = everyClass("feed-inbox-empty") { clickTag("feed-mode-inbox") }

    @Test fun feedFilterEditor() = everyClass("feed-filter-editor") {
        clickTag("feed-filter-action")
        pickFilter("feed-filter-type-VIDEO")
        pickFilter("feed-filter-type-SERIES")
        pickFilter("feed-filter-type-PODCAST", Polarity.EXCLUDE)
        waitForIdle()
    }

    /** Saved works of several families, lists and tags, three of them opened; the pages of two are cached, so they open with no extension. */
    private suspend fun seedCollection(graph: TestGraph, thumbs: Thumbs) {
        val hour = 3_600_000L
        fun work(n: Int, id: String, title: String, type: ContentType, status: TrackStatus, progress: Int, total: Int?, score: Int? = null, vararg tags: String) = TrackedWork(
            COMICS_SOURCE, id, type, title, "https://fake-tube.example.com/$id", thumbs.thumb(n), status, score, progress, total, addedAtMillis = NOW - n * hour, updatedAtMillis = NOW - n * hour,
        ).withTags(tags.toList())
        listOf(
            work(0, "cw-show", "Harbor Lights", ContentType.VIDEO, TrackStatus.CURRENT, 3, 12, 80, "Cozy"),
            work(1, "cw-comic", "Lantern Street", ContentType.COMIC, TrackStatus.CURRENT, 11, null, null, "Cozy"),
            work(2, "cw-book", "A Field Guide to Fixtures", ContentType.BOOK, TrackStatus.REPEATING, 1, 1),
            work(3, "cw-anime", "Paper Moon Station: the long way back to the pier", ContentType.VIDEO, TrackStatus.COMPLETED, 24, 24, 95, "Best adaptations"),
            work(4, "cw-planned", "Night Shift", ContentType.COMIC, TrackStatus.PLANNED, 0, 40),
            work(5, "cw-audio", "The Keeper of Tests", ContentType.AUDIOBOOK, TrackStatus.PAUSED, 2, 9),
            work(6, "cw-dropped", "Static on Channel Nine", ContentType.VIDEO, TrackStatus.DROPPED, 1, 10, 40),
        ).forEach { graph.db.tracked().upsert(it) }
        fun opened(id: String, title: String, n: Int, type: ContentType, name: String, hoursAgo: Int, position: Long, length: Long, finished: Boolean = false) = HistoryEntry(
            COMICS_SOURCE, "$id-$n", type, name, "https://fake-tube.example.com/$id/$n", positionMillis = position, durationMillis = length, finished = finished,
            lastWatchedAtMillis = NOW - hoursAgo * hour, entry = EntryRef(id, title, "s1", 1, n.toDouble()),
        )
        graph.db.history().insertAll(
            listOf(
                opened("cw-show", "Harbor Lights", 4, ContentType.VIDEO, "The long way to the pier", 1, 700_000, 1_500_000),
                opened("cw-comic", "Lantern Street", 11, ContentType.COMIC, "Chapter 11", 2, 23, 24, finished = true),
                opened("cw-book", "A Field Guide to Fixtures", 1, ContentType.BOOK, "A Field Guide to Fixtures", 4, 120_000, 400_000),
                HistoryEntry(
                    COMICS_SOURCE, "cw-talk", ContentType.PODCAST, "What the tide left on the pier", "https://fake-tube.example.com/cw-talk", creatorName = "Dockside Radio",
                    thumbnail = thumbs.thumb(5), positionMillis = 1_500_000, durationMillis = 3_600_000, lastWatchedAtMillis = NOW - 3 * hour,
                ),
            ),
        )
        graph.db.subscriptions().insertIgnore(listOf(publisher("cw-comic", "Lantern Street", thumbs.thumb(1)).copy(kind = SubscriptionKind.SERIES)))
        suspend fun cache(id: String, key: String, json: String) = graph.db.channelCache().put(ChannelCacheEntry(COMICS_SOURCE, id, key, json, NOW))
        listOf(Triple("cw-show", "Harbor Lights", 0), Triple("cw-comic", "Lantern Street", 1)).forEach { (id, title, cover) ->
            val type = if (id == "cw-comic") "comic" else "video"
            val count = if (id == "cw-comic") "" else ""","entryCount":12"""
            cache(id, "series", """{"id":"$id","title":"$title","url":"https://fake-tube.example.com/$id","type":"$type","poster":"${thumbs.thumb(cover)}","year":2024,"genres":["Mystery","Slice of life"],"description":"Two keepers and one lamp, on a pier that nobody visits.","sections":[{"id":"s1","title":"Part 1","number":1$count}]}""")
            val entries = (1..4).joinToString(",") { n -> """{"id":"$id-$n","type":"$type","title":"Entry $n","url":"https://fake-tube.example.com/$id/$n","thumbnail":"${thumbs.thumb(n)}","entry":{"seriesId":"$id","seriesTitle":"$title","sectionId":"s1","section":1,"number":$n}}""" }
            cache(id, "season:s1", """{"items":[$entries]}""")
        }
    }

    /** Library's list of every saved work, which a phone keeps behind a tile. */
    private fun ComposeUiTest.openAll() {
        open(s(Res.string.nav_library))
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("library-tile-WORKS").fetchSemanticsNodes().isNotEmpty() || onAllNodesWithTag("tracked-card").fetchSemanticsNodes().isNotEmpty() }
        if (onAllNodesWithTag("library-tile-WORKS").fetchSemanticsNodes().isNotEmpty()) clickTag("library-tile-WORKS")
        waitForIdle()
    }

    private fun ComposeUiTest.openWork(title: String) {
        openAll()
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasTestTag("tracked-card") and hasContentDescription(title)).fetchSemanticsNodes().isNotEmpty() }
        onNode(hasTestTag("tracked-card") and hasContentDescription(title)).performScrollTo().performClick()
        // why: the pointer stays where the card was, over one of the page's tiles, and whether that shows as hovered differs between runs
        parkPointer()
        waitForIdle()
    }

    // why: the line of the next release comes after the page and moves the rows under it, so a press that starts before it misses
    private fun ComposeUiTest.openFollowedWork(title: String) {
        openWork(title)
        waitForTag("next-release")
        waitForIdle()
    }

    /** The types of media beside every work, or as tiles on a phone, with the Continue row. */
    @Test fun library() = everyClass("library", ::seedCollection) {
        open(s(Res.string.nav_library))
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("continue-row").fetchSemanticsNodes().isNotEmpty() }
    }

    /** SFW mode in its Blur style over a saved work that history knows as adult. */
    @Test fun libraryBlurred() = listOf(false, true).forEach { dark ->
        val adult: suspend (TestGraph, Thumbs) -> Unit = { graph, thumbs ->
            seedCollection(graph, thumbs)
            graph.db.history().get(COMICS_SOURCE, "cw-show-4")?.let { graph.db.history().upsert(it.copy(contentRating = ContentRating.EROTICA)) }
            graph.prefs.set(MaxContentRatingPref, ContentRating.EROTICA)
            graph.prefs.set(SfwModePref, true)
        }
        shot(Width.COMPACT, dark, "library-blurred", adult) {
            openAll()
            waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("continue-row").fetchSemanticsNodes().isNotEmpty() }
        }
    }

    @Test fun libraryNoMatches() = everyClass("library-no-matches", ::seedCollection) {
        openAll()
        filterCollection(shown = listOf("status-DROPPED", "tag-Cozy"))
        clickTag("collection-filter-apply")
    }

    /** What narrows the collection: a media family, a status left out and a tag. */
    @Test fun libraryFiltered() = everyClass("library-filtered", ::seedCollection) {
        openAll()
        filterCollection(shown = listOf("media-SERIES"), hidden = listOf("status-DROPPED", "tag-Cozy"))
        clickTag("collection-filter-apply")
    }

    /** A saved view with a change made since, and its menu open over the list. */
    @Test fun librarySavedViews() = everyClass("library-saved-views", { graph, thumbs ->
        seedCollection(graph, thumbs)
        val views = graph.get<SavedViewRepository>()
        val calm = views.create(ViewSurface.COLLECTION, "Calm nights", ViewQuery(listOf(ViewFacet(FacetKind.WORK_TAG.name, "Cozy")), sort = "TITLE"))
        val old = views.create(ViewSurface.COLLECTION, "Old reading list", ViewQuery(listOf(ViewFacet(FacetKind.WORK_TAG.name, "Reading club"))))
        // why: the fixed clock makes both the same age, and then their random ids would order them
        views.reorder(ViewSurface.COLLECTION, listOf(calm, old))
        views.setStartView(ViewSurface.COLLECTION, calm)
    }) {
        openAll()
        clickTag("collection-status-CURRENT")
        clickTag("collection-filter-action")
        clickTag("collection-views-action")
    }

    /** The Feed's saved views in their dialog: one pinned to open first, one whose source is gone. */
    @Test fun feedManageViews() = everyClass("feed-manage-views", { graph, _ -> seedFeedViews(graph) }) {
        clickTag("feed-filter-action")
        clickTag("feed-views-action")
        open(s(CoreRes.string.views_manage))
    }

    /** A view that has lost its only group shows no items. */
    @Test fun feedViewBlocked() = everyClass("feed-view-blocked", { graph, _ -> seedFeedViews(graph, ViewFacet(GROUP_FACET, "404", name = "Morning news")) }) {
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("feed-views-blocked").fetchSemanticsNodes().isNotEmpty() }
    }

    /** Two views of the Feed, which opens on the first, one of [first]. */
    private suspend fun seedFeedViews(graph: TestGraph, first: ViewFacet = ViewFacet(FacetKind.MEDIA.name, ContentType.VIDEO.name)) {
        val views = graph.get<SavedViewRepository>()
        val morning = views.create(ViewSurface.FEED, "Morning", ViewQuery(listOf(first), mode = "RECENT"))
        val long = views.create(ViewSurface.FEED, "Long reads", ViewQuery(listOf(ViewFacet(FacetKind.SOURCE.name, "old-site", name = "Old site")), mode = "RECENT"))
        // why: the fixed clock makes both the same age, and then their random ids would order them
        views.reorder(ViewSurface.FEED, listOf(morning, long))
        views.setStartView(ViewSurface.FEED, morning)
    }

    @Test fun libraryFilterEditor() = everyClass("library-filter-editor", ::seedCollection) {
        openAll()
        filterCollection(shown = listOf("media-SERIES"), hidden = listOf("status-DROPPED"))
    }

    /** Opens the collection's filter editor and stages what it shows only and what it hides. */
    private fun ComposeUiTest.filterCollection(shown: List<String>, hidden: List<String> = emptyList()) {
        clickTag("collection-filter-action")
        shown.forEach { pickFilter("collection-filter-$it") }
        hidden.forEach { pickFilter("collection-filter-$it", Polarity.EXCLUDE) }
        waitForIdle()
    }

    /** My lists: three made by hand, one of them pinned and one with nothing in it, one by rules and the ready-made ones. */
    @Test fun libraryLists() = everyClass(
        "library-lists",
        { graph, thumbs ->
            seedCollection(graph, thumbs)
            graph.tracking.createList("To watch with Ana")
            graph.tracking.pinList("Cozy", true)
            graph.get<SavedViewRepository>().create(ViewSurface.COLLECTION, "Finished comics and shows", ViewQuery(listOf(ViewFacet(FacetKind.STATUS.name, "COMPLETED"))))
            graph.prefs.set(StartSectionPref, LibrarySection.LISTS)
        },
    ) {
        open(s(Res.string.nav_library))
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("list-card").fetchSemanticsNodes().size >= 5 }
    }

    /** Every saved work on a phone, behind its tile. */
    @Test fun libraryAll() = listOf(false, true).forEach { dark -> shot(Width.COMPACT, dark, "library-all", ::seedCollection) { openAll() } }

    /** The saved works as rows. */
    @Test fun libraryList() = listOf(Width.COMPACT, Width.EXPANDED).forEach { w ->
        val rows: suspend (TestGraph, Thumbs) -> Unit = { graph, thumbs ->
            seedCollection(graph, thumbs)
            graph.prefs.set(LayoutScreen.LIBRARY.pref, FeedDensity.LIST)
        }
        shot(w, true, "library-list", rows, darkOnly = true) {
            open(s(Res.string.nav_library))
            if (w == Width.COMPACT) clickTag("library-tile-WORKS")
            waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("tracked-row").fetchSemanticsNodes().isNotEmpty() }
        }
    }

    // why: the showcase keeps videos alone, so these shots keep some music in every way the page shows
    private suspend fun seedKeptMusic(graph: TestGraph, thumbs: Thumbs) {
        graph.prefs.set(StartSectionPref, LibrarySection.MUSIC)
        val artists = listOf("Kite Season", "Mira Vale", "Neon Harbor", "The Quiet Fleet")
        artists.forEachIndexed { i, name -> graph.db.subscriptions().upsert(Subscription(MUSIC_SOURCE, "a$i", name, avatar = thumbs.square(i), addedAtMillis = NOW - i, lastRefreshMillis = NOW, family = ContentType.MUSIC.name)) }
        val songs = listOf("Paper Lanterns", "Glasshouse", "Low Orbit", "Saltwater Radio", "Northbound", "Amber Hours", "Slow Tide", "3AM Drive").mapIndexed { i, title ->
            PlayItem(MUSIC_SOURCE, "s$i", ContentType.MUSIC, title, "https://harbor.songs/s$i", "a${i % 4}", artists[i % 4], thumbs.square(i), 180L + i * 17)
        }
        // why: a round takes a follow's family from its items in the feed
        graph.db.feed().upsertAll(songs.take(4).map { FeedItem(it.source, it.itemId, it.creatorId!!, it.creatorName!!, it.type, it.title, it.url, thumbnail = it.thumbnail, publishedAtMillis = NOW, fetchedAtMillis = NOW) })
        val lists = graph.playlistRepository
        // why: the clock stands still here, so lists made in turn would share a time and be told apart by a random id
        listOf("Evening walk" to songs.take(5), "Focus" to songs.drop(4)).forEachIndexed { i, (name, items) ->
            val id = graph.db.playlists().insert(Playlist(id = 1_000L + i, name = name, createdAtMillis = NOW + i))
            items.forEach { lists.addToPlaylist(id, it) }
        }
        songs.take(3).forEach { lists.toggleBuiltin(BuiltinPlaylist.LIKED, it) }
        songs.takeLast(2).forEach { graph.history.recordProgress(it, 30_000, 200_000, live = false) }
        listOf("Tidal Rooms" to 2, "Night Ferries" to 5, "Harbor Lights EP" to 7).forEachIndexed { i, (title, cover) ->
            graph.db.tracked().upsert(saved(MUSIC_SOURCE, "album$i", title, ContentType.MUSIC, thumbs.square(cover), TrackStatus.CURRENT, 0))
        }
    }

    @Test fun libraryMusic() = everyClass("library-music", ::seedKeptMusic) {
        open(s(Res.string.nav_library))
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("shelf-ALBUMS").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun libraryMusicSongs() = listOf(Width.COMPACT, Width.EXPANDED).forEach { w ->
        shot(w, true, "library-music-songs", ::seedKeptMusic, darkOnly = true) {
            open(s(Res.string.nav_library))
            clickTag("media-part-ITEMS")
        }
    }

    @Test fun libraryVideos() = listOf(Width.COMPACT, Width.EXPANDED).forEach { w ->
        shot(w, true, "library-videos", seedMore = { graph, _ -> graph.prefs.set(StartSectionPref, LibrarySection.VIDEOS) }, darkOnly = true) {
            open(s(Res.string.nav_library))
            waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("media-parts").fetchSemanticsNodes().isNotEmpty() }
        }
    }

    @Test fun libraryHistory() = every("library-history", seedMore = { graph, _ -> graph.prefs.set(StartSectionPref, LibrarySection.HISTORY) }) { open(s(Res.string.nav_library)) }

    /** Saved and not followed: the page offers Follow beside the list. */
    @Test fun seriesSaved() = everyClass("series-saved", ::seedCollection) { openWork("Harbor Lights") }

    /** Saved and followed. */
    @Test fun seriesFollowed() = everyClass("series-followed", ::seedCollection) { openWork("Lantern Street") }

    /** A long comic followed and saved: eight volumes, two read, the newest chapters waiting in the Inbox and one chapter in two languages. */
    private suspend fun seedLongComic(graph: TestGraph, thumbs: Thumbs) {
        val id = "lc-comic"
        val title = "The Lighthouse Ledger"
        val source = "harbor.comics"
        val follow = publisher(id, title, thumbs.thumb(3)).copy(source = source, kind = SubscriptionKind.SERIES)
        val day = 86_400_000L
        fun ref(n: Int) = EntryRef(id, title, "v${(n + 4) / 5}", (n + 4) / 5, n.toDouble())
        graph.db.subscriptions().insertIgnore(listOf(follow))
        graph.db.followStates().upsertAll(listOf(FollowState(follow.source, id, baselineComplete = true, baselineAtMillis = NOW - 30 * day)))
        graph.db.inbox().insertIgnore((14..15).map { n -> pending(follow, "$id-$n", ContentType.COMIC, "Chapter $n", thumbs.thumb(3), NOW - (16 - n) * day, ref(n)) })
        graph.db.tracked().upsert(
            TrackedWork(source, id, ContentType.COMIC, title, "https://fake-tube.example.com/$id", thumbs.thumb(3), TrackStatus.CURRENT, null, 11, null, addedAtMillis = NOW - 9 * day, updatedAtMillis = NOW - day, notes = "Reread volume 2 before the finale.")
                .withTags(listOf("Cozy", "Lighthouses")),
        )
        graph.db.history().insertAll(
            (1..11).map { n ->
                HistoryEntry(source, "$id-$n", ContentType.COMIC, "Chapter $n", "https://fake-tube.example.com/$id/$n", positionMillis = if (n == 11) 6 else 23, durationMillis = 24, finished = n < 11, lastWatchedAtMillis = NOW - (12 - n) * day, entry = ref(n))
            },
        )
        val names = listOf("The keeper's first night", "Salt on the stairs", "A lamp for nobody", "What the fog left behind", "The long way to the pier")
        val sections = (1..8).joinToString(",") { v -> """{"id":"v$v","title":"Volume $v","number":$v,"entryCount":5,"thumbnail":"${thumbs.thumb(v + 2)}"}""" }
        val series = """{"id":"$id","title":"$title","url":"https://fake-tube.example.com/$id","type":"comic","sectionLabel":"volume","poster":"${thumbs.thumb(3)}","year":2019,"genres":["Mystery","Slice of life"],"ongoing":true,"languages":["en","pt-br"],"creator":{"id":"lc-author","name":"Mara Fielding"},"description":"Two keepers and one lamp, on a pier that nobody visits, and a ledger that names every ship before it sinks.","sections":[$sections]}"""
        val volumes = (1..8).associate { v ->
            val entries = (v * 5 - 4..v * 5).flatMap { n -> if (n == 12) listOf(n to "en", n to "pt-br") else listOf(n to "en") }.joinToString(",") { (n, language) ->
                """{"id":"$id-$n${if (language == "en") "" else "-pt"}","type":"comic","title":"${names[(n - 1) % 5]}","url":"https://fake-tube.example.com/$id/$n","language":"$language","group":"Harbor Scans","publishedAtMillis":${NOW - (16 - minOf(n, 15)) * day},"entry":{"seriesId":"$id","seriesTitle":"$title","sectionId":"v$v","section":$v,"number":$n}}"""
            }
            "v$v" to """{"items":[$entries]}"""
        }
        serve(graph, source, "Harbor Comics", id, series, volumes)
    }

    /** Installs [source], which has the one work [id] with [sections] by id, and finds the items of [found] by any search when it is given. */
    // why: the cache draws the page at once and the source answers with the same, so the shot holds no recovery card and does not wait on the JS runtime
    private suspend fun serve(graph: TestGraph, source: String, name: String, id: String, series: String, sections: Map<String, String>, found: String? = null) {
        (sections.mapKeys { "season:${it.key}" } + ("series" to series)).forEach { (key, json) -> graph.db.channelCache().put(ChannelCacheEntry(source, id, key, json, NOW)) }
        val code = "const sections = {${sections.entries.joinToString(",") { (k, v) -> "\"$k\": $v" }}}; globalThis.extension = { async series() { return $series; }, async section(id, section) { return sections[section]; }${if (found == null) "" else ", async search() { return { items: [$found] }; }"} };"
        val manifest = """{"id":"$source","name":"$name","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["fake-tube.example.com"],"capabilities":["detail"${if (found == null) "" else ",\"search\""}]}"""
        graph.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("fake-tube.example.com"))
    }

    /** A followed and saved show of three seasons and its specials, the second season part watched; [art] gives each season a picture of its own. */
    private suspend fun seedShow(graph: TestGraph, thumbs: Thumbs, art: Boolean) {
        val id = "ls-show"
        val title = "The Tidewatch Tapes"
        val source = "harbor.shows"
        val url = "https://fake-tube.example.com/$id"
        val follow = publisher(id, title, thumbs.thumb(5)).copy(source = source, kind = SubscriptionKind.SERIES)
        val day = 86_400_000L
        fun ref(s: Int, n: Int) = EntryRef(id, title, "s$s", s, n.toDouble())
        fun age(s: Int, n: Int) = NOW - (12 - minOf((s - 1) * 4 + n, 11)) * 7 * day
        graph.db.subscriptions().insertIgnore(listOf(follow))
        graph.db.followStates().upsertAll(listOf(FollowState(source, id, baselineComplete = true, baselineAtMillis = NOW - 90 * day)))
        graph.db.inbox().insertIgnore((3..4).map { n -> pending(follow, "$id-2-$n", ContentType.VIDEO, "Episode $n", thumbs.thumb(n), age(2, n), ref(2, n)) })
        graph.db.tracked().upsert(TrackedWork(source, id, ContentType.VIDEO, title, url, thumbs.thumb(5), TrackStatus.CURRENT, null, 5, null, addedAtMillis = NOW - 60 * day, updatedAtMillis = NOW - day))
        graph.db.history().insertAll(
            (1..6).map { at ->
                val s = (at + 3) / 4
                val n = (at - 1) % 4 + 1
                HistoryEntry(source, "$id-$s-$n", ContentType.VIDEO, "Episode $n", "$url/$s/$n", positionMillis = if (at == 6) 750_000 else 1_440_000, durationMillis = 1_440_000, finished = at < 6, lastWatchedAtMillis = NOW - (7 - at) * day, entry = ref(s, n))
            },
        )
        val names = listOf("The first reel is blank", "Low water", "Someone else's voice on the tape", "What the harbor master kept")
        fun thumbnail(s: Int) = if (art) ""","thumbnail":"${thumbs.thumb(s + 1)}"""" else ""
        val seasons = (1..3).joinToString(",") { s -> """{"id":"s$s","title":"Season $s","number":$s,"entryCount":4${thumbnail(s)}}""" } + """,{"id":"sp","title":"Specials","entryCount":1${thumbnail(4)}}"""
        val series = """{"id":"$id","title":"$title","url":"$url","type":"video","poster":"${thumbs.thumb(5)}","year":2021,"genres":["Mystery","Drama"],"ongoing":true,"creator":{"id":"ls-studio","name":"Pier Nine Pictures"},"description":"A box of tapes washes ashore, and every one of them was recorded next year.","sections":[$seasons]}"""
        fun episode(s: Int, n: Int) = """{"id":"$id-$s-$n","type":"video","title":"${names[n - 1]}","url":"$url/$s/$n","thumbnail":"${thumbs.thumb((s + n) % 6)}","durationSeconds":1440,"publishedAtMillis":${age(s, n)},"entry":{"seriesId":"$id","seriesTitle":"$title","sectionId":"s$s","section":$s,"number":$n}}"""
        val special = """{"id":"$id-sp-1","type":"video","title":"The missing reel","url":"$url/sp/1","durationSeconds":2700,"entry":{"seriesId":"$id","seriesTitle":"$title","sectionId":"sp"}}"""
        val sections = (1..3).associate { s -> "s$s" to """{"items":[${(1..4).joinToString(",") { n -> episode(s, n) }}]}""" } + ("sp" to """{"items":[$special]}""")
        serve(graph, source, "Harbor Shows", id, series, sections)
    }

    /** A followed and saved show of one list of episodes, from a source that sets no seasons. */
    private suspend fun seedSeasonless(graph: TestGraph, thumbs: Thumbs) {
        val id = "nl-show"
        val title = "The Night Lantern"
        val source = "harbor.shows"
        val url = "https://fake-tube.example.com/$id"
        graph.db.subscriptions().insertIgnore(listOf(publisher(id, title, thumbs.thumb(4)).copy(source = source, kind = SubscriptionKind.SERIES)))
        graph.db.tracked().upsert(TrackedWork(source, id, ContentType.VIDEO, title, url, thumbs.thumb(4), TrackStatus.CURRENT, null, 0, null, addedAtMillis = NOW, updatedAtMillis = NOW))
        val episodes = (1..3).joinToString(",") { n -> """{"id":"$id-$n","type":"video","title":"Night $n","url":"$url/$n","thumbnail":"${thumbs.thumb(n)}","durationSeconds":1440,"entry":{"seriesId":"$id","seriesTitle":"$title","sectionId":"all","number":$n}}""" }
        val series = """{"id":"$id","title":"$title","url":"$url","type":"video","poster":"${thumbs.thumb(4)}","description":"A lantern that is lit every night, on film.","sections":[{"id":"all","title":"Episodes","entryCount":3}]}"""
        serve(graph, source, "Harbor Shows", id, series, mapOf("all" to """{"items":[$episodes]}"""))
    }

    /** The show of [seedShow] as a work of two sources: the second one, of another name, has a season and an episode more and one without a number. The comic of it is saved too. */
    private suspend fun seedWork(graph: TestGraph, thumbs: Thumbs) {
        seedShow(graph, thumbs, art = false)
        val id = "pa-tapes"
        val title = "Tidewatch"
        val source = "pier.archive"
        val url = "https://fake-tube.example.com/$id"
        val counts = mapOf(1 to 4, 2 to 4, 3 to 5, 4 to 2)
        val names = listOf("The first reel is blank", "Low water", "Someone else's voice on the tape", "What the harbor master kept", "Nobody rewound it")
        fun episode(s: Int, n: Int) = """{"id":"$id-$s-$n","type":"video","title":"${names[n - 1]}","url":"$url/$s/$n","thumbnail":"${thumbs.thumb((s + n) % 6)}","durationSeconds":1440,"publishedAtMillis":${NOW - (20 - s * 4 - n) * 86_400_000L},"language":"en","group":"Dockside","entry":{"seriesId":"$id","seriesTitle":"$title","sectionId":"s$s","section":$s,"number":$n}}"""
        val seasons = counts.keys.joinToString(",") { """{"id":"s$it","title":"Season $it","number":$it}""" }
        val series = """{"id":"$id","title":"$title","url":"$url","type":"video","poster":"${thumbs.thumb(5)}","sections":[$seasons,{"id":"sp","title":"Specials"}]}"""
        val special = """{"id":"$id-sp-1","type":"video","title":"Behind the tapes","url":"$url/sp/1","durationSeconds":1800,"entry":{"seriesId":"$id","seriesTitle":"$title","sectionId":"sp"}}"""
        serve(graph, source, "Pier Archive", id, series, counts.entries.associate { (s, n) -> "s$s" to """{"items":[${(1..n).joinToString(",") { episode(s, it) }}]}""" } + ("sp" to """{"items":[$special]}"""))
        val show = WorkSourceInfo(WorkKey("harbor.shows", "ls-show"), "The Tidewatch Tapes", "https://fake-tube.example.com/ls-show", thumbs.thumb(5), ContentType.VIDEO)
        graph.get<WorkSourceRepository>().join(show, WorkSourceInfo(WorkKey(source, id), title, url, thumbs.thumb(5), ContentType.VIDEO))
        // why: the case of the title tells its card from the show's in Library
        graph.db.tracked().upsert(saved(COMICS_SOURCE, "tide-comic", "The Tidewatch tapes", ContentType.COMIC, thumbs.thumb(3), TrackStatus.CURRENT, 4))
    }

    /** [seedWork] and a third source, whose search finds the show and its extras. */
    private suspend fun seedSearchableWork(graph: TestGraph, thumbs: Thumbs) {
        seedWork(graph, thumbs)
        val id = "dl-tapes"
        val title = "Tidewatch Tapes"
        val url = "https://fake-tube.example.com/$id"
        val names = listOf("The first reel is blank", "Low water", "Someone else's voice on the tape", "What the harbor master kept", "Nobody rewound it")
        fun episode(s: Int, n: Int) = """{"id":"$id-$s-$n","type":"video","title":"${names[n - 1]}","url":"$url/$s/$n","durationSeconds":1440,"entry":{"seriesId":"$id","seriesTitle":"$title","sectionId":"s$s","section":$s,"number":$n}}"""
        val series = """{"id":"$id","title":"$title","url":"$url","type":"video","poster":"${thumbs.thumb(2)}","sections":[{"id":"s1","title":"Season 1","number":1},{"id":"s2","title":"Season 2","number":2},{"id":"sp","title":"Specials"}]}"""
        val special = """{"id":"$id-sp-1","type":"video","title":"Commentary","url":"$url/sp/1","durationSeconds":1800,"entry":{"seriesId":"$id","seriesTitle":"$title","sectionId":"sp"}}"""
        val sections = mapOf(1 to 4, 2 to 5).entries.associate { (s, n) -> "s$s" to """{"items":[${(1..n).joinToString(",") { episode(s, it) }}]}""" } + ("sp" to """{"items":[$special]}""")
        fun result(id: String, title: String, cover: Int) = """{"id":"$id","type":"video","kind":"series","title":"$title","url":"https://fake-tube.example.com/$id","thumbnail":"${thumbs.thumb(cover)}","creator":{"id":"pier-nine","name":"Pier Nine Pictures"}}"""
        serve(graph, "dock.library", "Dock Library", id, series, sections, listOf(result(id, title, 2), result("dl-extras", "The Tidewatch Tapes: Extras", 4)).joinToString(","))
    }

    private fun saved(source: String, id: String, title: String, type: ContentType, cover: String, status: TrackStatus, progress: Int) = TrackedWork(
        source, id, type, title, "https://fake-tube.example.com/$id", cover, status, null, progress, null, addedAtMillis = NOW - 86_400_000L, updatedAtMillis = NOW - 86_400_000L,
    )

    /** An album of two sides, one song of it a guest's. */
    private suspend fun seedAlbum(graph: TestGraph, thumbs: Thumbs) {
        val id = "hs-album"
        val title = "Songs for a Slipway"
        val url = "https://fake-tube.example.com/$id"
        graph.db.tracked().upsert(saved(MUSIC_SOURCE, id, title, ContentType.MUSIC, thumbs.square(2), TrackStatus.CURRENT, 0))
        val songs = listOf("Low Orbit", "Saltwater Radio", "Paper Lanterns", "The Tide Is a Clock", "Northbound", "Amber Hours")
        fun song(side: Int, n: Int): String {
            val artist = if (n == 3) """{"id":"guest","name":"Mira Vale"}""" else """{"id":"fleet","name":"The Quiet Fleet"}"""
            return """{"id":"$id-$side-$n","type":"music","title":"${songs[(side * 3 + n) % 6]}","url":"$url/$side/$n","durationSeconds":${160 + side * 23 + n * 17},"creator":$artist,"entry":{"seriesId":"$id","seriesTitle":"$title","sectionId":"d$side","section":$side,"number":$n}}"""
        }
        val series = """{"id":"$id","title":"$title","url":"$url","type":"music","poster":"${thumbs.square(2)}","year":2022,"genres":["Folk","Ambient"],"ongoing":false,"creator":{"id":"fleet","name":"The Quiet Fleet"},"description":"Recorded in one night in a boathouse, with the doors open.","sections":[{"id":"d1","title":"Side one","number":1},{"id":"d2","title":"Side two","number":2}]}"""
        serve(graph, MUSIC_SOURCE, "Harbor Songs", id, series, (1..2).associate { d -> "d$d" to """{"items":[${(1..6).joinToString(",") { song(d, it) }}]}""" })
    }

    /** A followed podcast, newest first: two episodes new, one part heard and the oldest two heard. */
    private suspend fun seedPodcast(graph: TestGraph, thumbs: Thumbs) {
        val id = "hr-show"
        val title = "Dockside Radio"
        val source = "harbor.radio"
        val url = "https://fake-tube.example.com/$id"
        val day = 86_400_000L
        val follow = publisher(id, title, thumbs.square(4)).copy(source = source, kind = SubscriptionKind.SERIES)
        fun ref(n: Int) = EntryRef(id, title, "all", null, n.toDouble())
        graph.db.subscriptions().insertIgnore(listOf(follow))
        graph.db.followStates().upsertAll(listOf(FollowState(source, id, baselineComplete = true, baselineAtMillis = NOW - 60 * day)))
        graph.db.inbox().insertIgnore((5..6).map { n -> pending(follow, "$id-$n", ContentType.PODCAST, "Episode $n", thumbs.square(4), NOW - (7 - n) * day, ref(n)) })
        graph.db.tracked().upsert(saved(source, id, title, ContentType.PODCAST, thumbs.square(4), TrackStatus.CURRENT, 2))
        graph.db.history().insertAll(
            (1..3).map { n ->
                HistoryEntry(source, "$id-$n", ContentType.PODCAST, "Episode $n", "$url/$n", positionMillis = if (n == 3) 1_120_000 else 2_700_000, durationMillis = 2_700_000, finished = n < 3, lastWatchedAtMillis = NOW - (5 - n) * day, entry = ref(n))
            },
        )
        val names = listOf("What the tide left on the pier", "A ferry with no passengers", "The last lamp keeper", "Salt, rope and other tools", "Who names the storms", "A map drawn from memory")
        val episodes = (6 downTo 1).joinToString(",") { n -> """{"id":"$id-$n","type":"podcast","title":"${names[n - 1]}","url":"$url/$n","durationSeconds":2700,"publishedAtMillis":${NOW - (7 - n) * day},"entry":{"seriesId":"$id","seriesTitle":"$title","sectionId":"all","number":$n}}""" }
        val series = """{"id":"$id","title":"$title","url":"$url","type":"podcast","poster":"${thumbs.square(4)}","year":2023,"genres":["Stories"],"ongoing":true,"creator":{"id":"hr-host","name":"Ines Calder"},"description":"One harbor, one microphone, and everyone who passes by.","sections":[{"id":"all","title":"Episodes"}]}"""
        serve(graph, source, "Harbor Radio", id, series, mapOf("all" to """{"items":[$episodes]}"""))
    }

    /** An audiobook of eight chapters, the third part heard. */
    private suspend fun seedAudiobook(graph: TestGraph, thumbs: Thumbs) {
        val id = "hb-book"
        val title = "The Keeper of Tests"
        val source = "harbor.audiobooks"
        val url = "https://fake-tube.example.com/$id"
        fun ref(n: Int) = EntryRef(id, title, "all", null, n.toDouble())
        graph.db.tracked().upsert(saved(source, id, title, ContentType.AUDIOBOOK, thumbs.square(6), TrackStatus.CURRENT, 2))
        graph.db.history().insertAll(
            (1..3).map { n ->
                HistoryEntry(source, "$id-$n", ContentType.AUDIOBOOK, "Chapter $n", "$url/$n", positionMillis = if (n == 3) 754_000 else 1_860_000, durationMillis = 1_860_000, finished = n < 3, lastWatchedAtMillis = NOW - (5 - n) * 3_600_000L, entry = ref(n))
            },
        )
        val names = listOf("The red lamp", "Green by morning", "A quiet harness", "What the clock knew", "The flaky bridge", "Two keepers", "An honest assertion", "Lights out")
        val chapters = names.mapIndexed { i, name -> """{"id":"$id-${i + 1}","type":"audiobook","title":"$name","url":"$url/${i + 1}","durationSeconds":${if (i < 3) 1_860 else 1_500 + i * 60},"narrators":["Nora Finch"],"entry":{"seriesId":"$id","seriesTitle":"$title","sectionId":"all","number":${i + 1}}}""" }
        val series = """{"id":"$id","title":"$title","url":"$url","type":"audiobook","poster":"${thumbs.square(6)}","year":2020,"genres":["Mystery"],"ongoing":false,"creator":{"id":"hb-author","name":"Mara Fielding"},"description":"Somebody has to stay awake until every light on the coast is green.","sections":[{"id":"all","title":"Chapters"}]}"""
        serve(graph, source, "Harbor Audiobooks", id, series, mapOf("all" to """{"items":[${chapters.joinToString(",")}]}"""))
    }

    /** A book imported on this device and read a third of the way in. */
    private suspend fun seedLocalBook(graph: TestGraph) {
        val text = listOf("Before the season" to 0, "Spring tides" to 0, "Reading the water" to 1, "Ropes and knots" to 1, "Summer fog" to 0, "Bells and horns" to 1, "The autumn log" to 0, "Winter lamps" to 0)
            .joinToString("\n\n") { (name, depth) -> "${"#".repeat(depth + 2)} $name\n\n${"The keeper writes down what the harbor does. ".repeat(20)}" }
        val hash = graph.localBooks.importBook(Buffer().writeUtf8("# The Harbor Almanac\n\n$text"), "almanac.md").hash
        val contents = graph.localBooks.work(hash).contents
        graph.history.recordProgress(graph.localBooks.entry(hash).toPlayItem(LOCAL_SOURCE), contents[3].offset + 200L, contents.last().offset + 900L, live = false)
    }

    // why: a phone's page starts with the header, so the entries below it are not composed until the page scrolls to them
    private val seriesPage = hasScrollToNodeAction() and (hasAnyDescendant(hasTestTag("detail-header")) or hasAnyDescendant(hasTestTag("volume-shelf")))

    private fun ComposeUiTest.scrollPageTo(m: SemanticsMatcher) {
        waitUntil(timeoutMillis = 10_000) { onAllNodes(seriesPage).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(seriesPage).onFirst().performScrollToNode(m)
        waitForIdle()
    }

    // why: beside its header the page has the list's tools in the bar, which does not scroll; elsewhere they are in the list
    private fun ComposeUiTest.showTool(m: SemanticsMatcher) {
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("detail-header").fetchSemanticsNodes().isNotEmpty() }
        if (onAllNodes(m).fetchSemanticsNodes().isEmpty()) scrollPageTo(m)
    }

    /** A comic page: what to continue, the shelf of volumes and the chosen one's chapters, read, part read and new. */
    @Test fun seriesVolumes() = everyClass("series-volumes", ::seedLongComic) { openFollowedWork("The Lighthouse Ledger") }

    /** A show whose seasons have no art of their own: each is the poster over its name, above the episodes of the one being watched. */
    @Test fun seriesSeasons() = everyClass("series-seasons", { graph, thumbs -> seedShow(graph, thumbs, art = false) }) { openWork("The Tidewatch Tapes") }

    /** A show from a source that sets no seasons: its shelf ends with the tile that makes one. */
    @Test fun seriesNoSeasons() = everyClass("series-no-seasons", ::seedSeasonless) {
        openWork("The Night Lantern")
        waitForTag("volume-new")
    }

    /** The same show from a source that has a picture of each season. */
    @Test fun seriesSeasonCovers() = everyClass("series-season-covers", { graph, thumbs -> seedShow(graph, thumbs, art = true) }) { openWork("The Tidewatch Tapes") }

    /** A work of two sources: each entry once with the source it plays from, the chips that list one alone, and the sources with the comic of it in the pane. */
    @Test fun workPage() = everyClass("work-page", ::seedWork) {
        openFollowedWork("The Tidewatch Tapes")
        waitForSources()
        // why: the episode that comes under where the card was would show as hovered
        parkPointer()
    }

    /** The sources of a work: a sheet on a narrow page, the pane's section beside the contents; the menu of the second is open. */
    @Test fun workSources() = everyClass("work-sources", ::seedWork) {
        openFollowedWork("The Tidewatch Tapes")
        waitForSources()
        if (onAllNodesWithTag("detail-sources-chip").fetchSemanticsNodes().isNotEmpty()) clickTag("detail-sources-chip")
        onNode(hasContentDescription(s(CoreRes.string.work_source_actions, "Pier Archive"))).performClick()
        waitForIdle()
    }

    /** Where to watch an episode that both sources have. */
    @Test fun workWatchIn() = everyClass("work-watch-in", ::seedWork) {
        openFollowedWork("The Tidewatch Tapes")
        waitForSources()
        val row = hasTestTag("episode") and hasContentDescription("Low water", substring = true) or (hasTestTag("episode-current") and hasContentDescription("Low water", substring = true))
        scrollPageTo(row)
        onNode(hasContentDescription(s(CoreRes.string.common_more)) and hasAnyAncestor(row)).performClick()
        clickTag("entry-open-in")
    }

    /** How the episodes of a source match those of the work, season by season. */
    @Test fun workMatch() = everyClass("work-match", ::seedWork) {
        openFollowedWork("The Tidewatch Tapes")
        waitForSources()
        if (onAllNodesWithTag("detail-sources-chip").fetchSemanticsNodes().isNotEmpty()) clickTag("detail-sources-chip")
        onNode(hasContentDescription(s(CoreRes.string.work_source_actions, "Pier Archive"))).performClick()
        onNode(hasText(s(Res.string.work_match_episodes))).performClick()
        waitForTag("match-row")
    }

    private fun ComposeUiTest.searchForSource() {
        openFollowedWork("The Tidewatch Tapes")
        waitForSources()
        if (onAllNodesWithTag("detail-sources-chip").fetchSemanticsNodes().isNotEmpty()) clickTag("detail-sources-chip")
        onNode(hasText(s(Res.string.work_source_add))).performScrollTo().performClick()
        waitForTag("add-source-result")
        waitForIdle()
    }

    /** What the installed sources find by the title of a work: a page on a phone, a dialog in a wider window. */
    @Test fun workAddSource() = everyClass("work-add-source", ::seedSearchableWork) { searchForSource() }

    /** How the entries of a source would match, before it is added. */
    @Test fun workAddMatch() = everyClass("work-add-match", ::seedSearchableWork) {
        searchForSource()
        onNode(hasContentDescription(s(Res.string.work_add_from, "Tidewatch Tapes", "Dock Library"))).performClick()
        waitForTag("match-row")
    }

    /** The show of [seedShow] saved, and the same one from another source, which is not. */
    private suspend fun seedSameShow(graph: TestGraph, thumbs: Thumbs) {
        seedShow(graph, thumbs, art = false)
        val id = "pa-tapes"
        val url = "https://fake-tube.example.com/$id"
        val series = """{"id":"$id","title":"The Tidewatch Tapes","url":"$url","type":"video","poster":"${thumbs.thumb(2)}","sections":[{"id":"s1","title":"Season 1","number":1,"entryCount":1}]}"""
        val episode = """{"id":"$id-1","type":"video","title":"The first reel is blank","url":"$url/1","thumbnail":"${thumbs.thumb(3)}","durationSeconds":1440,"entry":{"seriesId":"$id","seriesTitle":"The Tidewatch Tapes","sectionId":"s1","section":1,"number":1}}"""
        serve(graph, "pier.archive", "Pier Archive", id, series, mapOf("s1" to """{"items":[$episode]}"""))
    }

    /** What the page asks when the show it saves looks like a saved one. */
    @Test fun workSame() = sceneShot(
        "work-same",
        seed = ::seedSameShow,
        steps = {
            waitForTag("episode")
            clickTag("detail-save")
            onNode(hasText(s(CoreRes.string.common_save)) and hasClickAction() and !hasTestTag("detail-save")).performClick()
            waitForTag("same-work")
        },
    ) { graph, _ ->
        val route = remember { SeriesRoute("pier.archive", "pa-tapes") }
        SeriesScreen(route, {}, {}, viewModel = remember { testSeriesViewModel(graph, route) })
    }

    /** A work of two sources in Library: one card, which says how many it has. */
    @Test fun librarySources() = listOf(false, true).forEach { dark -> shot(Width.COMPACT, dark, "library-sources", ::seedWork) { openAll() } }

    // why: the sources are read after the page is there, and the counts are the last to come
    private fun ComposeUiTest.waitForSources() {
        val sources = hasTestTag("detail-sources-chip") or hasTestTag("detail-sources")
        waitUntil(timeoutMillis = 10_000) { onAllNodes(sources).fetchSemanticsNodes().isNotEmpty() }
        showTool(hasTestTag("source-filter"))
        // why: on a phone the filter is below the screen, and the way to it takes the header and its sources chip off the page
        onAllNodes(seriesPage).onFirst().performScrollToIndex(0)
        waitForIdle()
    }

    /** The search, filters and order over the chapters. */
    @Test fun seriesTools() = everyClass("series-tools", ::seedLongComic) {
        openFollowedWork("The Lighthouse Ledger")
        showTool(hasTestTag("volume-tools"))
        clickTag("volume-tools")
        scrollPageTo(hasTestTag("entry-unfinished"))
        clickTag("entry-unfinished")
    }

    /** Picked chapters and the bar that acts on them. */
    @Test fun seriesSelection() = everyClass("series-selection", ::seedLongComic) {
        openFollowedWork("The Lighthouse Ledger")
        val row = hasContentDescription("The keeper's first night", substring = true)
        scrollPageTo(row)
        onNode(row).performTouchInput { longClick() }
        waitForIdle()
    }

    /** The list a long shelf opens as. */
    @Test fun seriesVolumePicker() = everyClass("series-volume-picker", ::seedLongComic) {
        openFollowedWork("The Lighthouse Ledger")
        showTool(hasContentDescription(s(CoreRes.string.series_volume_options)))
        onNode(hasContentDescription(s(CoreRes.string.series_volume_options))).performClick()
        clickTag("volume-see-all")
    }

    /** An album: its sides beside About, and songs led by their number. */
    @Test fun seriesAlbum() = everyClass("series-album", ::seedAlbum) { openWork("Songs for a Slipway") }

    /** A podcast: how much there is, the episode to go on with, and what is new. */
    @Test fun seriesPodcast() = everyClass("series-podcast", ::seedPodcast) { openWork("Dockside Radio") }

    /** An audiobook in chapters. */
    @Test fun seriesAudiobook() = everyClass("series-audiobook", ::seedAudiobook) { openWork("The Keeper of Tests") }

    /** A book on this device: its own table of contents, with the line being read. */
    @Test fun localBook() = everyClass("local-book", { graph, _ -> seedLocalBook(graph) }) {
        openWork("The Harbor Almanac")
        waitForTag("book-contents-row")
    }

    /** A playlist of the user's, left in its second item. */
    @Test fun playlist() = everyClass(
        "playlist",
        { graph, _ ->
            graph.prefs.set(StartSectionPref, LibrarySection.PLAYLISTS)
            val id = graph.db.playlists().list().first { it.name == "Retro computing" }.id
            val second = graph.playlistRepository.playlistItems(id).first()[1].entry.toPlayItem()
            graph.history.recordProgress(second, 200_000, (second.durationSeconds ?: 600) * 1000, live = false)
        },
    ) {
        open(s(Res.string.nav_library))
        // why: the medium pane fits one card per row, so the fourth playlist is composed only once the grid scrolls to it
        val grid = hasScrollToNodeAction() and hasAnyDescendant(hasTestTag("playlist-card"))
        waitUntil(timeoutMillis = 10_000) { onAllNodes(grid).fetchSemanticsNodes().isNotEmpty() }
        val card = hasTestTag("playlist-card") and hasContentDescription("Retro computing, ", substring = true)
        onNode(grid).performScrollToNode(card)
        onNode(card).performClick()
        waitForTag("detail-primary")
        // why: the pointer stays where the card was, and which of the page's rows shows as hovered there differs between runs
        onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(Offset.Zero) }
    }

    /** A source's playlist before it is saved. */
    @Test fun remotePlaylist() = sceneShot(
        "remote-playlist",
        listOf(Width.COMPACT, Width.EXPANDED),
        seed = { graph, thumbs ->
            val names = listOf("Splicing a wet rope", "Knots that hold", "Knots that let go", "A net in one evening", "Painting below the waterline", "Oars from scrap wood")
            val items = names.mapIndexed { i, name -> """{"id":"r$i","type":"video","title":"$name","url":"https://fake-tube.example.com/r$i","thumbnail":"${thumbs.thumb(i)}","durationSeconds":${420 + i * 61}}""" }.joinToString(",")
            val manifest = """{"id":"harbor.lists","name":"Harbor Lists","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["fake-tube.example.com"],"capabilities":["detail"]}"""
            val code = "globalThis.extension = { async playlist() { return { items: [$items] }; } };"
            graph.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("fake-tube.example.com"))
        },
        steps = { waitUntil(timeoutMillis = 10_000) { onAllNodes(hasContentDescription("Splicing a wet rope", substring = true)).fetchSemanticsNodes().isNotEmpty() } },
    ) { graph, _ ->
        val route = remember { RemotePlaylistRoute("harbor.lists", "ropes", "Rope work for beginners", itemCount = 6, creatorId = "tamsin", creatorName = "Tamsin at the Dock") }
        RemotePlaylistScreen(route, {}, {}, remember { testRemotePlaylistViewModel(graph, route) })
    }

    // why: from expanded About sits under the header, which series-volumes already shows
    @Test fun seriesAbout() = listOf(Width.COMPACT, Width.MEDIUM).forEach { w ->
        listOf(false, true).forEach { dark ->
            shot(w, dark, "series-about", ::seedLongComic, if (w == Width.MEDIUM) 700 else w.dp) {
                openFollowedWork("The Lighthouse Ledger")
                clickTag("detail-tab-about")
            }
        }
    }

    // why: for a scene the app is not opened for (a component with no destination of its own, or a page whose way there is not the point), drawn alone over fixture data; medium is 700 dp, inside the medium class
    @OptIn(DelicateCoilApi::class)
    private fun sceneShot(
        name: String,
        widths: List<Width> = Width.entries,
        gate: ContentGate = ContentGate(),
        seed: suspend (TestGraph, Thumbs) -> Unit = { _, _ -> },
        steps: ComposeUiTest.() -> Unit = {},
        scene: @Composable (TestGraph, Thumbs) -> Unit,
    ) = widths.forEach { w ->
        listOf(false, true).filter { runs(w, it) }.forEach { dark ->
            fontScale.floatValue = 1f
            val thumbs = Thumbs(File(work, "thumbs"))
            val fixture = testFixture(testDatabase()) { d, _ -> TestGraph(d, clock = { NOW }, cacheDir = work.toOkioPath()) }
            runBlocking { seed(fixture.graph, thumbs) }
            runDesktopComposeUiTest(if (w == Width.MEDIUM) 700 else w.dp, w.height) {
                // why: an App shot before this one leaves its loader behind, which refuses files outside that App's own folders
                SingletonImageLoader.setUnsafe { ImageLoader.Builder(it).build() }
                setContent {
                    CompositionLocalProvider(LocalDensity provides density(), LocalContentGate provides gate) {
                        focus = LocalFocusManager.current
                        TestHost(fixture.graph, shell = testShell(rail = w != Width.COMPACT, large = w == Width.EXPANDED)) {
                            TybaTheme(colors = if (dark) TybaDark else TybaLight) {
                                Surface { scene(fixture.graph, thumbs) }
                            }
                        }
                    }
                }
                waitForIdle()
                warmThumbnails(thumbs)
                steps()
                settle("$name ${w.label} dark=$dark")
                compareToGolden("${w.label}-${if (dark) "dark" else "light"}-$name.png")
            }
            runBlocking { fixture.close() }
        }
    }

    private fun detailShot(name: String, widths: List<Width> = Width.entries, gate: ContentGate = ContentGate(), steps: ComposeUiTest.() -> Unit = {}, model: (LinkEvents, Thumbs) -> DetailModel) = sceneShot(name, widths, gate, steps = steps) { graph, thumbs ->
        val shown = remember { model(testLinkEvents(graph), thumbs) }
        DetailPage(shown, "detail", {}, { bar -> AppBar(bar.title, onBack = {}, container = bar.container) { bar.actions() } }, contents = rows())
    }

    // why: each step is drawn from its state, so no shot waits for a sign-in; the tests of the page go through them (TelegramScreenTest)
    private fun telegramShot(name: String, state: TelegramUiState, steps: ComposeUiTest.() -> Unit = {}, fill: TelegramForm.() -> Unit = {}) = sceneShot("telegram-$name", listOf(Width.COMPACT, Width.EXPANDED), steps = steps) { _, _ ->
        val form = remember { TelegramForm().apply { region = "BR" }.apply(fill) }
        TelegramContentPage(state, form, noTelegramEvents, {}, {})
    }

    private val telegramKeyPage = TelegramPage.Key(stored = false, signedIn = false)
    private val telegramCodePage = TelegramPage.Code(TelegramStep.Code(TelegramCodeWay.TELEGRAM_APP, 5, TelegramCodeWay.SMS))

    private val noTelegramEvents = TelegramEvents({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})

    @Test fun telegramKey() = telegramShot("key", TelegramUiState(telegramKeyPage))

    @Test fun telegramKeyRejected() = telegramShot("key-rejected", TelegramUiState(telegramKeyPage, refusal = TelegramRefusal.Key)) {
        keyId = "20481234"
        keyHash = ("01234567" + "89abcdef").repeat(2)
    }

    @Test fun telegramKeyHelp() = telegramShot("key-help", TelegramUiState(telegramKeyPage, plainText = true), steps = { onNodeWithTag("telegram-key-trouble").performScrollTo().performClick() })

    @Test fun telegramConnect() = telegramShot("connect", TelegramUiState(TelegramPage.Connect(null, endedElsewhere = false), SignInWay.PHONE))

    @Test fun telegramQrCode() = telegramShot("qr", TelegramUiState(TelegramPage.Connect("tg://login?token=fixture", endedElsewhere = false), SignInWay.QR_CODE))

    @Test fun telegramCode() = telegramShot("code", TelegramUiState(telegramCodePage)) { phone = "11900000000" }

    @Test fun telegramCodeWrong() = telegramShot("code-wrong", TelegramUiState(telegramCodePage, refusal = TelegramRefusal.Code)) {
        phone = "11900000000"
        code = "12345"
    }

    @Test fun telegramPassword() = telegramShot("password", TelegramUiState(TelegramPage.Password("the usual"), waitSeconds = 90))

    @Test fun telegramAccount() = telegramShot("account", TelegramUiState(TelegramPage.Account("Robin Pier", 3, 20_481_234)))

    @Test fun telegramChannelsEmpty() = sceneShot("telegram-channels-empty", listOf(Width.COMPACT, Width.EXPANDED)) { _, _ ->
        TelegramChannelsPage(TelegramChannelsUiState(emptyList()), TelegramChannelsEvents({}, { _, _ -> }, {}) { null }, {})
    }

    @Test fun telegramChannels() = sceneShot("telegram-channels", listOf(Width.COMPACT, Width.EXPANDED)) { _, thumbs ->
        val names = listOf("Harbor Days", "The Bakery", "Paper Press", "Dockside Radio", "Fog Signals")
        val rows = names.mapIndexed { i, name -> ChannelRowUi(i.toLong(), name, if (i < 3) TelegramPick(i.toLong(), name, TelegramContent.entries[i]) else null) }
        TelegramChannelsPage(TelegramChannelsUiState(rows), TelegramChannelsEvents({}, { _, _ -> }, {}) { TelegramChannelDetails(48_000 / (it.toInt() + 1), File(java.net.URI(thumbs.square(it.toInt()))).readBytes().toByteString()) }, {})
    }

    @Test fun detailRich() = detailShot("detail-rich") { links, thumbs -> richDetail(links, cover = thumbs.thumb(5)) }

    // why: from expanded About sits under the header, which detail-rich already shows
    @Test fun detailAbout() = detailShot("detail-about", listOf(Width.COMPACT, Width.MEDIUM), steps = { clickTag("detail-tab-about") }) { links, thumbs -> richDetail(links, cover = thumbs.thumb(5)) }

    @Test fun detailSparse() = detailShot("detail-sparse") { _, _ -> sparseDetail() }

    @Test fun detailBlurred() = detailShot("detail-blurred", gate = ContentGate(sfwMode = true, style = SfwStyle.BLUR)) { links, thumbs ->
        richDetail(links, rating = ContentRating.EROTICA, cover = thumbs.thumb(5))
    }

    // why: a source has channel pages only with an extension that declares them; its answers are the cached ones, so the bundle is never run
    private suspend fun seedLanterns(graph: TestGraph, thumbs: Thumbs) {
        val hour = 3_600_000L
        val repo = "https://extensions.example.org/index.json"
        graph.db.extensions().insertRepos(listOf(Repo(repo, "", NOW)))
        listOf("fake-tube" to "Fake Tube", "fake-live" to "Fake Live").forEach { (id, name) ->
            val manifest = """{"id":"$id","name":"$name","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["$id.example.com"],"capabilities":["creator","detail"]}"""
            graph.db.extensions().upsertInstalled(InstalledExtension(id, repo, name, "1.0.0", manifest, "", "sig", NOW))
        }
        val about = "Two people restore lamps from a pier that nobody visits, and film the work.\n\nNew films on Sundays."
        graph.db.subscriptions().insertIgnore(
            listOf(
                publisher("lantern-films", "Lantern Films", thumbs.square(1)).copy(description = about),
                publisher("lantern-street", "Lantern Street", thumbs.thumb(5)).copy(source = "fake-live", kind = SubscriptionKind.SERIES, description = "A lamplighter finds a street that is on no map."),
                Subscription("rss", "https://pier.example.org/feed", "The Pier Journal", addedAtMillis = NOW, lastRefreshMillis = NOW, description = "Letters from the pier, one a week."),
            ),
        )
        suspend fun cache(source: String, id: String, key: String, json: String) = graph.db.channelCache().put(ChannelCacheEntry(source, id, key, json, NOW))
        val text = about.replace("\n", "\\n")
        cache("fake-tube", "lantern-films", "creator", """{"id":"lantern-films","name":"Lantern Films","url":"https://fake-tube.example.com/lantern-films","avatar":"${thumbs.square(1)}","banner":"${thumbs.thumb(2)}","description":"$text","subscribers":128000,"tabs":["videos","live","playlists","community"],"tags":["restoration","slow films"]}""")
        val films = (1..8).joinToString(",") { n -> """{"id":"lf-$n","type":"video","title":"Restoring lamp number $n","url":"https://fake-tube.example.com/lf-$n","thumbnail":"${thumbs.thumb(n)}","durationSeconds":${600 + n * 61},"publishedAtMillis":${NOW - n * 24 * hour}}""" }
        cache("fake-tube", "lantern-films", "tab:videos", """{"items":[$films]}""")
        fun stored(source: String, creator: String, name: String, id: String, type: ContentType, title: String, n: Int, entry: EntryRef? = null) = FeedItem(
            source, id, creator, name, type, title, "https://$source.example.com/$id", thumbnail = thumbs.thumb(n), publishedAtMillis = NOW - n * 20 * hour, fetchedAtMillis = NOW - n * 20 * hour, entry = entry,
        )
        val street = (1..4).map { n -> stored("fake-live", "lantern-street", "Lantern Street", "ls-$n", ContentType.COMIC, "Chapter $n", 5 - n, EntryRef("lantern-street", "Lantern Street", "s1", 1, n.toDouble())) }
        graph.db.feed().upsertAll(
            street + (1..4).map { n -> stored("fake-tube", "lantern-films", "Lantern Films", "lf-$n", ContentType.VIDEO, "Restoring lamp number $n", n) } +
                (1..5).map { n -> stored("rss", "https://pier.example.org/feed", "The Pier Journal", "pj-$n", ContentType.VIDEO, "Letter $n from the pier", n) },
        )
        graph.history.recordProgress(street[1].toPlayItem(), 7, 24, live = false)
    }

    private fun channelShot(name: String, route: ChannelRoute, widths: List<Width> = Width.entries, steps: ComposeUiTest.() -> Unit = {}) = sceneShot(name, widths, seed = ::seedLanterns, steps = steps) { graph, _ ->
        ChannelScreen(route, {}, onView = {}, onBack = {}, onOpenPlaylist = {}, viewModel = remember { testChannelViewModel(graph, route) })
    }

    private val lanternFilms = ChannelRoute("fake-tube", "lantern-films", "Lantern Films")

    private fun ComposeUiTest.waitForTag(tag: String) = waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    /** Followed, with the source's own tabs. */
    @Test fun channel() = channelShot("channel", lanternFilms) { waitForTag("detail-section") }

    @Test fun channelAbout() = channelShot("channel-about", lanternFilms, listOf(Width.COMPACT, Width.MEDIUM)) { clickTag("detail-tab-about") }

    /** A source with no channel pages: the stored feed. */
    @Test fun channelLocal() = channelShot("channel-local", ChannelRoute("rss", "https://pier.example.org/feed", "The Pier Journal")) { waitForTag("channel-notice") }

    private fun linkShot(name: String, widths: List<Width> = Width.entries, steps: ComposeUiTest.() -> Unit) = sceneShot(
        name,
        widths,
        seed = { graph, thumbs ->
            seedLanterns(graph, thumbs)
            val films = checkNotNull(graph.db.subscriptions().get("fake-tube", "lantern-films"))
            val street = checkNotNull(graph.db.subscriptions().get("fake-live", "lantern-street"))
            graph.mediaLinkRepository.renameMediaLink(graph.mediaLinkRepository.newMediaLink(films.asMember(), street.asMember(ContentType.COMIC)), "Everything Lantern")
        },
        steps = steps,
    ) { graph, _ ->
        val route = remember { MediaLinkRoute(runBlocking { graph.mediaLinkRepository.mediaLinks().first().links.single().id }) }
        MediaLinkScreen(route, {}, onBack = {}, viewModel = remember { testMediaLinkViewModel(graph, route) })
    }

    /** Recent: both members' items and the series' Continue, each with its source. */
    @Test fun mediaLink() = linkShot("media-link") { waitForTag("link-continue") }

    @Test fun mediaLinkAbout() = linkShot("media-link-about", listOf(Width.COMPACT, Width.MEDIUM)) { clickTag("detail-tab-about") }

    /** A channel member's tab: its own Follow and page, and the source's tabs under the link's. */
    @Test fun mediaLinkMember() = linkShot("media-link-member") {
        waitForTag("link-tab-member")
        onAllNodesWithTag("link-tab-member").onFirst().performClick()
        waitForTag("link-member")
    }

    /** Info over a reader (docs/reader.md): a sheet on compact, a dialog above. */
    @Composable
    private fun InfoScene(graph: TestGraph, item: PlayItem, work: InfoWork) {
        val events = remember { ReaderInfoEvents(testLinkEvents(graph), NoMenu) {} }
        Box(Modifier.fillMaxSize()) { ReaderInfoDialog(readerDetail(item, work, "Fixture Comics", events, {}), {}, {}, {}) }
    }

    @Test fun readerInfo() = sceneShot("reader-info") { graph, thumbs -> InfoScene(graph, infoChapter, InfoWork(infoSeries(thumbs.thumb(5)))) }

    @Test fun readerInfoSparse() = sceneShot("reader-info-sparse", listOf(Width.COMPACT, Width.MEDIUM)) { graph, _ -> InfoScene(graph, PlayItem("t.ext", "z", ContentType.COMIC, "Untitled zine", ""), InfoWork()) }

    @Test fun playerDetails() = sceneShot("player-details", listOf(Width.COMPACT, Width.MEDIUM)) { graph, _ -> OpenVideoDetails(graph, richPlaying()) }

    /** The audio page with nothing queued: the panel beside it, and the sheet that peeks on a phone. */
    @Test fun audioPlayer() = sceneShot("audio-player", listOf(Width.COMPACT, Width.EXPANDED)) { graph, _ -> AudioScene(graph) }

    @Test fun audioAbout() = sceneShot("audio-about", listOf(Width.EXPANDED), steps = { onNodeWithTag("audio-tab-about").performClick() }) { graph, _ -> AudioScene(graph) }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun AudioScene(graph: TestGraph) = PlayerActionsTestHost(graph) {
        AudioPlayer(remember { testPlayerUi(graph) }, richPlaying(type = ContentType.MUSIC), EngineState(positionMillis = 600_000, durationMillis = 1_325_000), emptyQueue(), AudioPlayerEvents({}))
    }

    /** The book reader with no book to draw: its message under the bar with Back and Info. */
    @Test fun bookNotOnDevice() = sceneShot(
        "book-not-on-device",
        listOf(Width.COMPACT, Width.EXPANDED),
        steps = { waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("book-message").fetchSemanticsNodes().isNotEmpty() } },
    ) { graph, _ ->
        val player = remember { testPlayerUi(graph).apply { readingBook = PlayItem(LOCAL_SOURCE, "absent", ContentType.BOOK, "Tides", "") } }
        BookReaderScreen(player, WatchControls.None)
    }

    @Test fun browse() = every("browse") { open(s(Res.string.nav_browse)) }

    @Test fun subscriptions() = every("subscriptions") {
        val label = s(CoreRes.string.nav_subscriptions)
        val more = s(CoreRes.string.common_more_options)
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasContentDescription(more)).fetchSemanticsNodes().isNotEmpty() }
        // why: a narrow Feed keeps Subscriptions in its overflow
        val inBar = onAllNodes(hasContentDescription(label) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
        if (!inBar) open(more, description = true)
        open(label, description = inBar)
        // why: the pointer that picked the menu's row would hover the chip under it
        parkPointer()
    }

    @Test fun settings() = every("settings") { open(s(CoreRes.string.nav_settings)) }

    /** The first page of the introduction as the first of four, whatever number of steps it has (docs/ui.md). */
    @Test fun welcome() = sceneShot("welcome") { _, _ -> FirstRunFlow(FirstRunEvents(onLeave = {}, onImported = {}), steps = List(4) { FirstRunSteps.first() }) }

    /** The introduction's sources as the second step of four: nothing installed, and the end of the list with an installed one of each kind. */
    @Test fun sources() = sourcesShot("sources")

    @Test fun sourcesInstalled() = sourcesShot("sources-installed", installed = listOf(openBooks, homeServer, liveChannel)) { onNodeWithTag("sources-add-repo").performScrollTo() }

    private fun sourcesShot(name: String, installed: List<Manifest> = emptyList(), steps: ComposeUiTest.() -> Unit = {}) = sceneShot(
        name,
        seed = { graph, _ ->
            graph.extensions.seedOfficialRepo()
            installed.forEach { PressedInstalls(graph).put(it) }
        },
        steps = {
            // why: the lists come through the ViewModel's own scope, which waitForIdle does not see
            waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("source-open-books").fetchSemanticsNodes().isNotEmpty() }
            steps()
        },
    ) { graph, _ ->
        val model = remember { SourcesViewModel(PressedInstalls(graph, officialFixture), graph.prefs) }
        val page: FirstRunStep = { SourcesScreen(it, viewModel = model) }
        FirstRunFlow(FirstRunEvents(onLeave = {}, onImported = {}), step = 1, steps = List(4) { page })
    }

    /** The introduction's last step, for what runs on the device (docs/ui.md), as the fifth of five: nothing downloaded, translation coming, translation here and both here. */
    @Test fun onDevice() = onDeviceShot("on-device") { _, _ -> }

    @Test fun onDeviceDownloading() = onDeviceShot("on-device-downloading") { translation, _ ->
        pressDownload("device-translation")
        translation.progress(ModelPair("en", "pt"), 18_000_000)
        waitForText(s(Res.string.onboarding_device_note_running))
    }

    @Test fun onDeviceTranslationReady() = onDeviceShot("on-device-translation-ready") { translation, _ ->
        pressDownload("device-translation")
        translation.arrive(ModelPair("en", "pt"))
        waitForText(s(Res.string.onboarding_device_translation_ready))
    }

    @Test fun onDeviceReady() = onDeviceShot("on-device-ready") { translation, dictation ->
        pressDownload("device-translation")
        translation.arrive(ModelPair("en", "pt"))
        pressDownload("device-dictation")
        dictation.arrive(dictation.models.first())
        waitForText(s(Res.string.onboarding_device_note_ready))
    }

    private fun onDeviceShot(name: String, steps: ComposeUiTest.(FakeDeviceModels, FakeVoiceModels) -> Unit) {
        // why: each shot of the scene has a graph, and so downloads, of its own
        var translation = FakeDeviceModels()
        var dictation = FakeVoiceModels()
        sceneShot(
            name,
            seed = { graph, _ ->
                translation = FakeDeviceModels()
                dictation = FakeVoiceModels()
                graph.koin.loadModules(
                    listOf(
                        module {
                            single<DeviceModels> { translation }
                            single<DeviceTranslator> { FakeDeviceTranslator(available = true) }
                            single<VoiceModels> { dictation }
                            single<SpeechRecognizer> { FakeSpeechRecognizer(available = true) }
                            single<VoiceRecorder> { FakeVoiceRecorder() }
                        },
                    ),
                )
                graph.prefs.set(OtherLanguagesPref, "pt-BR")
            },
            steps = {
                // why: what the device can do is read off the main thread, which waitForIdle does not see
                waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("device-translation-download").fetchSemanticsNodes().isNotEmpty() }
                steps(translation, dictation)
                parkPointer()
            },
        ) { _, _ ->
            val page: FirstRunStep = { OnDeviceScreen(it) }
            FirstRunFlow(FirstRunEvents(onLeave = {}, onImported = {}), step = 4, steps = List(5) { page })
        }
    }

    private fun ComposeUiTest.pressDownload(tag: String) {
        onNodeWithTag("$tag-download").performScrollTo().performClick()
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("$tag-cancel").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun ComposeUiTest.waitForText(text: String) = waitUntil(timeoutMillis = 15_000) { onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    @Test fun changelog() = every("settings-changelog") {
        open(s(CoreRes.string.nav_settings))
        category(SettingsCategory.ABOUT)
        open(s(CoreRes.string.about_changelog))
        parkPointer()
    }

    // why: the later categories are below the fold of the overview and the side list
    private fun ComposeUiTest.category(category: SettingsCategory) {
        onAllNodes(hasText(s(category.title)) and hasClickAction()).onFirst().performScrollTo().performClick()
        waitForIdle()
        parkPointer()
    }

    // why: the pointer stays where the last click was, and whether what comes under it shows as hovered is a matter of timing
    private fun ComposeUiTest.parkPointer() {
        onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(Offset.Zero) }
        waitForIdle()
    }

    @Test fun settingsLibrary() = everyClass("settings-library") {
        open(s(CoreRes.string.nav_settings))
        category(SettingsCategory.LIBRARY)
    }

    @Test fun settingsNetwork() = everyClass("settings-network") {
        open(s(CoreRes.string.nav_settings))
        category(SettingsCategory.NETWORK)
    }

    @Test fun settingsNotifications() = everyClass("settings-notifications") {
        open(s(CoreRes.string.nav_settings))
        category(SettingsCategory.NOTIFICATIONS)
    }

    /** A phone that blocks notifications and stops background work, as each section says it. */
    @Test fun settingsNotificationsBlocked() = sceneShot(
        "settings-notifications-blocked",
        listOf(Width.COMPACT),
        seed = { graph, _ -> graph.prefs.set(NewUploadsPref, true) },
    ) { _, _ ->
        CompositionLocalProvider(LocalBackgroundReach provides Blocked) {
            SettingsScreen(SettingsSection.NOTIFICATIONS, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}))
        }
    }

    private object Blocked : BackgroundReach {
        override val batteryExempt = MutableStateFlow(false)
        override val notificationsAllowed = MutableStateFlow(false)
        override val backgroundLimit = MutableStateFlow(BackgroundLimit.STOPPED)
        override fun requestBatteryExemption() = Unit
    }

    // why: the search view is a window of its own with a caret that blinks, which a shot of the app's root neither shows nor waits out, so its results are drawn alone

    /** What a search of Settings answers: each setting with its place, and what a row that does not always show depends on. */
    @Test fun settingsSearch() = listOf(false, true).filter { runs(Width.COMPACT, it) }.forEach { dark ->
        fontScale.floatValue = 1f
        val fixture = testFixture()
        runDesktopComposeUiTest(Width.COMPACT.dp, Width.COMPACT.height) {
            setContent {
                CompositionLocalProvider(LocalDensity provides density()) {
                    focus = LocalFocusManager.current
                    TestHost(fixture.graph, shell = testShell()) {
                        TybaTheme(colors = if (dark) TybaDark else TybaLight) {
                            Surface(Modifier.fillMaxSize()) { Column { SettingsSearchResults("DNS") {} } }
                        }
                    }
                }
            }
            waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(s(CoreRes.string.net_doh_filter)) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
            settle("settings-search dark=$dark")
            compareToGolden("${Width.COMPACT.label}-${if (dark) "dark" else "light"}-settings-search.png")
        }
        runBlocking { fixture.close() }
    }

    @Test fun settingsScreenLayouts() = everyClass("settings-screen-layouts") {
        open(s(CoreRes.string.nav_settings))
        category(SettingsCategory.APPEARANCE)
        onAllNodes(hasText(s(CoreRes.string.settings_section_screen_layouts)) and hasClickAction()).onFirst().performScrollTo().performClick()
        waitForIdle()
    }

    private lateinit var deviceModels: FakeDeviceModels
    private val fromEnglish = ModelPair("en", "pt")

    /** AI in use by somebody who reads Portuguese, with the files of [here] on this device, which [translates] or not. */
    private suspend fun seedAi(graph: TestGraph, vararg here: ModelPair, translates: Collection<TranslatedField> = emptyList()) {
        deviceModels = FakeDeviceModels()
        graph.koin.loadModules(
            listOf(
                module {
                    single<DeviceModels> { deviceModels }
                    single<DeviceTranslator> { FakeDeviceTranslator() }
                },
            ),
        )
        graph.prefs.set(AiEnabledPref, true)
        graph.prefs.set(KeptLanguagesPref, "pt")
        graph.prefs.set(OtherLanguagesPref, "pt-BR")
        here.forEach(deviceModels::arrive)
        if (translates.isNotEmpty()) graph.get<TranslationProviders>().choose(DEVICE_PROVIDER, translates, automatic = false)
    }

    /** A server of the person's own and an outside service that text may not go to yet, beside this device. */
    private suspend fun seedProviders(graph: TestGraph) {
        seedAi(graph, fromEnglish, translates = TranslatedField.entries)
        val providers = graph.get<TranslationProviders>()
        providers.save(ProviderDraft(name = "Harbor server", baseUrl = "http://127.0.0.1:11434/v1", model = "gemma3:4b"))
        providers.save(ProviderDraft(name = "Lighthouse Cloud", baseUrl = "https://api.example.com/v1", model = "beacon-1", modelName = "Beacon 1", external = true))
    }

    /** Settings › Artificial intelligence and what [steps] open there. */
    private fun aiShot(name: String, seed: suspend (TestGraph) -> Unit, widths: List<Width> = listOf(Width.COMPACT, Width.EXPANDED), steps: ComposeUiTest.() -> Unit = {}) = widths.forEach { w ->
        listOf(false, true).forEach { dark ->
            shot(w, dark, "settings-ai-$name", { graph, _ -> seed(graph) }) {
                open(s(CoreRes.string.nav_settings))
                category(SettingsCategory.AI)
                steps()
                parkPointer()
            }
        }
    }

    /** Presses the row that says [label], once it is there. */
    private fun ComposeUiTest.row(label: String) {
        val row = hasText(label) and hasClickAction()
        waitUntil(timeoutMillis = 10_000) { onAllNodes(row).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(row).onFirst().performScrollTo().performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.openThisDevice() {
        row(s(CoreRes.string.ai_device))
        waitForTag("ai-device-en")
    }

    @Test fun settingsAiFirst() = aiShot("first", { seedAi(it) }) { waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(s(CoreRes.string.ai_device)) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() } }

    @Test fun settingsAi() = aiShot("on", { seedAi(it, fromEnglish, translates = TranslatedField.entries) })

    @Test fun settingsAiDeviceEmpty() = aiShot("device-empty", { seedAi(it) }) { openThisDevice() }

    /** The question before a download over a metered connection, which says the most. */
    @Test fun settingsAiDownload() = aiShot(
        "download",
        {
            seedAi(it)
            it.device.metered.value = true
        },
    ) {
        openThisDevice()
        clickTag("ai-device-en")
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(s(CoreRes.string.dlmenu_download)) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun settingsAiDownloadStopped() = aiShot("download-stopped", { seedAi(it) }, listOf(Width.COMPACT)) {
        openThisDevice()
        deviceModels.progress(fromEnglish, 18_000_000)
        waitForIdle()
        deviceModels.fail(fromEnglish, ModelProblem.STOPPED)
        waitForTag("ai-device-import")
    }

    /** A language that is here and one on its way. */
    @Test fun settingsAiDevice() = aiShot(
        "device",
        {
            seedAi(it, fromEnglish, translates = TranslatedField.entries)
            deviceModels.progress(ModelPair("ja", "pt"), 4_000_000)
        },
    ) {
        row(s(CoreRes.string.ai_device))
        clickTag("ai-provider-$DEVICE_PROVIDER")
        waitForTag("ai-device-ja")
    }

    @Test fun settingsAiProviders() = aiShot("providers", ::seedProviders) {
        row(s(CoreRes.string.ai_device))
        waitForTag("ai-provider-$DEVICE_PROVIDER")
    }

    /** Who translates subtitles and when, with the test of this device that only they have. */
    @Test fun settingsAiChoose() = aiShot("choose", ::seedProviders) {
        row(s(CoreRes.string.ai_what))
        row(s(CoreRes.string.ai_subtitles))
        waitForTag("ai-test-device")
    }

    @Test fun settingsAiChooseAll() = aiShot("choose-all", ::seedProviders, listOf(Width.COMPACT)) {
        row(s(CoreRes.string.ai_what))
        row(s(SettingsRes.string.ai_choose_all))
        waitForTag("ai-choose-$DEVICE_PROVIDER")
    }

    /** The player's list of subtitles with the ones AI makes, a while ahead of what plays. */
    @Test fun playerAiSubtitles() = sceneShot(
        "player-ai-subtitles",
        listOf(Width.COMPACT, Width.EXPANDED),
        seed = { graph, _ -> seedAi(graph, fromEnglish, translates = listOf(TranslatedField.SUBTITLE)) },
        steps = { waitForTag("ai-subtitles-with") },
    ) { _, _ ->
        val item = PlayItem("t.ext", "v", ContentType.VIDEO, "Splicing a wet rope", "u")
        val made = AiSubtitles("en", "pt-BR", DEVICE_PROVIDER, "This device", FieldStatus.RUNNING, selected = true, aheadMillis = 200_000)
        CompositionLocalProvider(LocalSubtitleTranslator provides { onDismiss -> KindOfTextScreen(TranslatedField.SUBTITLE, onDismiss) }) {
            val c = controlState(NowPlaying(item, loading = false, streams = Streams(emptyList())), EngineState(subtitleTracks = listOf(Track("1", null, "en"), Track("2", null, "ja")), selectedSubtitle = "1"), listOf("pt"), made)
            val tracks = TrackLists(c, "1", null, onSubtitle = {}, onAiSubtitles = {}, onAudio = {}, onTranslate = null, onLanguages = {})
            val style = SubtitleStyle(SubtitleAppearance(), 0, 0L..0L, {}, {}, {})
            BoxWithConstraints(Modifier.fillMaxSize()) {
                HudPanel(PlayerDrawerTab.TRACKS, HudPanels(tracks, style, 1f, {}, PlayerOptionGroups(emptyList(), emptyList()), null) {}, sheet = maxWidth < 600.dp, maxWidth, maxHeight, 12.dp, 56.dp, {}, {})
            }
        }
    }

    /** Comments with the control of their translation: one translated, the others not yet. */
    @Test fun commentsTranslated() = sceneShot(
        "comments-translated",
        listOf(Width.COMPACT),
        seed = { graph, _ -> seedAi(graph, fromEnglish, translates = listOf(TranslatedField.COMMENT)) },
        steps = {
            open(s(CoreRes.string.ai_text_translate))
            waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(s(CoreRes.string.title_language_show_original)) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        },
    ) { graph, _ ->
        val page = rememberScrollState()
        val scope = rememberCoroutineScope()
        val item = PlayItem("t.ext", "v", ContentType.VIDEO, "Splicing a wet rope", "u")
        val texts = listOf("I have used this splice for twenty years and never had one slip.", "Does it hold in salt water?", "Best channel on the pier.")
        val threads = remember {
            CommentThreads(scope, graph.prefs.pref(autoloadPref(AutoloadList.COMMENTS))) { Page(texts.mapIndexed { i, text -> Comment("c$i", text, CreatorRef("UC$i", "@deckhand$i")) }) }
        }
        Column(Modifier.fillMaxSize().verticalScroll(page).padding(16.dp)) {
            CommentsBelow(threads, item, {}, page, CommentLinks(testLinkEvents(graph), testItemActions(graph).menuEvents(), {}), language = rememberCommentLanguage(item, "en"))
        }
    }

    /** What is asked where a source does not say what language a text is in, with a language here and the way to the others. */
    @Test fun aiLanguageQuestion() = sceneShot(
        "ai-language-question",
        listOf(Width.COMPACT, Width.EXPANDED),
        seed = { graph, _ -> seedAi(graph, fromEnglish, translates = listOf(TranslatedField.TITLE)) },
        steps = { waitForTag("device-language-other") },
    ) { graph, _ -> Box(Modifier.fillMaxSize()) { DeviceNeeds(null, "pt-BR", graph.get<DeviceLanguages>(), {}, {}) } }
}
