package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowButtonStrip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowTitleBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_continue
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_finish
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_skip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_step
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** What the introduction tells the app: [onLeave] when it is finished or skipped, [onImported] when a step brought something in, [onClose] for Back from the first step, null where there is nowhere to go back to, and [onStep] when it turns to a step. */
@Immutable
internal class FirstRunEvents(val onLeave: () -> Unit, val onImported: () -> Unit, val onClose: (() -> Unit)? = null, val onStep: (Int) -> Unit = {})

/** What a step draws with: whether it sits in the [wide] pane rather than on a phone's whole window, and [onImported] to say it brought something in. */
@Immutable
internal class FirstRunPage(val wide: Boolean, val onImported: () -> Unit)

/** One step's page, between the flow's bar and its button; it scrolls by itself. */
internal typealias FirstRunStep = @Composable (FirstRunPage) -> Unit

/** The steps in order; a new one is a line here. */
internal val FirstRunSteps: List<FirstRunStep> = listOf(
    { WelcomeStep(it) },
    { SourcesScreen(it) },
    { BringScreen(it) },
    { PreferencesScreen(it) },
    { OnDeviceScreen(it) },
)

/** [FirstRunSteps], without the last where [onDevice] says that this device can do nothing of what it offers. */
internal fun firstRunSteps(onDevice: Boolean): List<FirstRunStep> = if (onDevice) FirstRunSteps else FirstRunSteps.dropLast(1)

// why: the approved frame's pane, which a taller window leaves in the middle
private val PaneHeight = 736.dp

/** The introduction over the whole app (docs/ui.md): [steps] one after the other, on the whole of a compact window and in a pane in the middle of a wider one. It opens at [step]. */
@Composable
internal fun FirstRunFlow(events: FirstRunEvents, modifier: Modifier = Modifier, step: Int = 0, steps: List<FirstRunStep> = FirstRunSteps) {
    // why: above the two layouts, so a window that changes size stays at its step, also in the middle of a turn
    val pager = rememberPagerState(step.coerceIn(steps.indices)) { steps.size }
    val scope = rememberCoroutineScope()
    val onStep by rememberUpdatedState(events.onStep)
    LaunchedEffect(pager) { snapshotFlow { pager.targetPage }.collect { onStep(it) } }
    val window = LocalShell.current.window
    val wide = window.atLeastMedium
    val c = MaterialTheme.colorScheme
    Surface(modifier.fillMaxSize().testTag("first-run"), color = if (wide) c.surfaceContainerLow else c.surface) {
        Column {
            if (wide) WindowButtonStrip() else WindowTitleBar()
            if (wide) {
                // why: a phone held sideways is this wide too, and has no height to spare
                val margin = if (window.windowSizeClass.isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND)) Spacing.xl else Spacing.sm
                Box(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(margin), Alignment.Center) {
                    Surface(Modifier.widthIn(max = Sizes.formMax).heightIn(max = PaneHeight).fillMaxSize(), shape = MaterialTheme.shapes.extraLarge) { Steps(events, steps, pager, scope, wide = true) }
                }
            } else {
                Steps(events, steps, pager, scope, wide = false, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Steps(events: FirstRunEvents, steps: List<FirstRunStep>, pager: PagerState, scope: CoroutineScope, wide: Boolean, modifier: Modifier = Modifier) {
    val reduce = reduceMotion()
    val turn: (Int) -> Unit = { to -> scope.launch { if (reduce) pager.scrollToPage(to) else pager.animateScrollToPage(to) } }
    // why: the target, not the page still sliding away, so the bar and the button say where a press already led, and a second press goes on from there
    val at = pager.targetPage
    val back: (() -> Unit)? = if (at > 0) ({ turn(at - 1) }) else events.onClose
    BackHandler(enabled = back != null) { back?.invoke() }
    Column(modifier.testTag("first-run-page").fillMaxSize()) {
        StepBar(pager, back, events.onLeave, Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)))
        val page = FirstRunPage(wide, events.onImported)
        // why: a swipe turns the page on a phone; the pane has the buttons, and its later steps hold rows and fields a mouse drags over
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), userScrollEnabled = !wide) { i -> Box(Modifier.fillMaxSize(), Alignment.TopCenter) { steps[i](page) } }
        val last = at == steps.lastIndex
        StepButton(stringResource(if (last) Res.string.onboarding_finish else Res.string.onboarding_continue), wide) { if (last) events.onLeave() else turn(at + 1) }
    }
}

/** Back, where the person is among the steps, and Skip. */
@Composable
private fun StepBar(pager: PagerState, onBack: (() -> Unit)?, onSkip: () -> Unit, modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.sm).heightIn(min = Sizes.touchTarget)) {
    if (onBack != null) IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CoreRes.string.nav_back), onBack, Modifier.align(Alignment.CenterStart))
    if (pager.pageCount > 1) StepIndicator(pager.targetPage, pager.pageCount, Modifier.align(Alignment.Center))
    TextButton(onSkip, Modifier.align(Alignment.CenterEnd)) { Text(stringResource(Res.string.onboarding_skip)) }
}

/** A bar per step, filled up to the one showing. */
@Composable
private fun StepIndicator(at: Int, count: Int, modifier: Modifier = Modifier) {
    val label = stringResource(Res.string.onboarding_step, at + 1, count)
    Row(modifier.clearAndSetSemantics { contentDescription = label }, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        repeat(count) { i ->
            Box(Modifier.size(width = 28.dp, height = 4.dp).background(if (i <= at) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.shapes.extraSmall))
        }
    }
}

/** The one button that goes on, across a phone's width and at the end of the pane's bottom. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StepButton(label: String, wide: Boolean, onClick: () -> Unit) = Surface(color = if (wide) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainer) {
    Column {
        if (wide) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(horizontal = if (wide) Spacing.xxl else Spacing.lg, vertical = Spacing.lg),
            horizontalArrangement = Arrangement.End,
        ) {
            val size = if (wide) Modifier.widthIn(min = 160.dp).heightIn(min = Sizes.touchTarget) else Modifier.fillMaxWidth().heightIn(min = ButtonDefaults.MediumContainerHeight)
            Button(onClick, ButtonDefaults.shapes(), size.testTag("first-run-next")) { Text(label) }
        }
    }
}
