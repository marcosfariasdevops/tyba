package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.Ad
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.AdReport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.AdReportOption
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelAds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.linkDomain
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ad_about
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ad_about_body
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ad_label
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ad_recommended
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ad_report
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ad_report_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ad_report_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ad_report_needs_payment
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ad_report_no_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ad_report_too_old
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ad_shown_by
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.link_open
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The ad of a creator's page, for each place that shows it: the end of its lists and that of the viewer, which says while it [covers] the page. */
@Stable
class AdPlace(internal val ads: ChannelAds, internal val links: LinkEvents) {
    var covers: Boolean by mutableStateOf(false)
}

/** The ad of [place] after the last item, and nothing while there is none; [inViewer] is the one of the viewer. */
@Composable
fun AdAtEnd(place: AdPlace, modifier: Modifier = Modifier, inViewer: Boolean = false) {
    val ad by place.ads.ad.collectAsStateWithLifecycle()
    SideEffect(place) { place.ads.arrive() }
    // why: a grid passes over an item without a size, and this one has to say that it was reached
    Box(modifier.fillMaxWidth().heightIn(min = 1.dp), contentAlignment = Alignment.Center) {
        ad?.let { AdCard(it, place, onScreen = inViewer == place.covers) }
    }
}

@Composable
private fun AdCard(ad: Ad, place: AdPlace, onScreen: Boolean) = OutlinedCard(Modifier.widthIn(max = AD_MAX).fillMaxWidth().testTag("ad"), shape = MaterialTheme.shapes.large) {
    Column(Modifier.padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.xs, bottom = Spacing.sm)) {
        AdHeader(ad, place.ads)
        Column(Modifier.padding(end = Spacing.sm).onWholeOnScreen(onScreen) { place.ads.onSeen(ad) }) {
            Text(ad.title, style = MaterialTheme.typography.titleSmall)
            if (ad.text.isNotBlank()) Text(ad.text, Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ad.picture?.let { picture ->
            val bytes = remember(picture) { picture.toByteArray() }
            AsyncImage(bytes, null, Modifier.padding(top = Spacing.md, end = Spacing.sm).heightIn(max = PICTURE_MAX).clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Fit)
        }
        AdButton(ad, place)
    }
}

@Composable
private fun AdHeader(ad: Ad, ads: ChannelAds) {
    var asksAbout by remember(ad) { mutableStateOf(false) }
    var reports by remember(ad) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BadgeBox(color = MaterialTheme.colorScheme.tertiaryContainer) { BadgeText(stringResource(if (ad.recommended) CoreRes.string.ad_recommended else CoreRes.string.ad_label), MaterialTheme.colorScheme.onTertiaryContainer) }
        Text(stringResource(CoreRes.string.ad_shown_by, ad.shownBy), Modifier.padding(horizontal = Spacing.sm).weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        IconAction(Icons.Outlined.Info, stringResource(CoreRes.string.ad_about), { asksAbout = true })
        if (ad.canBeReported) {
            OverflowAction { close ->
                OverflowItem(stringResource(CoreRes.string.ad_report), Icons.Outlined.Flag) {
                    close()
                    reports = true
                }
            }
        }
    }
    if (asksAbout) AboutAd(ad) { asksAbout = false }
    if (reports) ReportAd(ad, ads) { reports = false }
}

@Composable
private fun AdButton(ad: Ad, place: AdPlace) {
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var confirming by remember(ad) { mutableStateOf(false) }
    val open = { if (uri.openWeb(ad.url)) place.ads.onOpened(ad) }
    FilledTonalButton(
        { scope.launch { if (ad.ownPage || place.links.isTrusted(ad.url)) open() else confirming = true } },
        Modifier.padding(top = Spacing.md).heightIn(min = 48.dp).testTag("ad-open"),
        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
    ) {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(ad.button.ifBlank { stringResource(CoreRes.string.link_open) })
    }
    if (confirming) {
        ExternalLinkDialog(ad.url, onDismiss = { confirming = false }, onOpen = { trust ->
            confirming = false
            linkDomain(ad.url)?.takeIf { trust }?.let { d -> scope.launch { place.links.trust(d) } }
            open()
        })
    }
}

@Composable
private fun AboutAd(ad: Ad, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(CoreRes.string.ad_about)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(Spacing.md)) {
            ad.about.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            Text(stringResource(CoreRes.string.ad_about_body, ad.shownBy), style = MaterialTheme.typography.bodyMedium)
        }
    },
    confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_close)) } },
)

/** Reports [ad], with the reasons that the service asks for along the way, and says how it went. */
@Composable
private fun ReportAd(ad: Ad, ads: ChannelAds, onDone: () -> Unit) {
    val notices = LocalNotices.current
    val scope = rememberCoroutineScope()
    var question by remember(ad) { mutableStateOf<AdReport.Ask?>(null) }
    var busy by remember(ad) { mutableStateOf(false) }
    // why: a reported ad goes from the page at once, and takes with it what would still look up the words
    val notice = reportNotice(ad.shownBy)

    fun send(option: AdReportOption?) {
        if (busy) return
        busy = true
        scope.launch {
            val answer = ads.report(ad, option)
            busy = false
            if (answer is AdReport.Ask) {
                question = answer
            } else {
                notices.show(notice(answer))
                onDone()
            }
        }
    }
    SideEffect(ad) { send(null) }
    question?.let { asked ->
        AlertDialog(
            onDismissRequest = onDone,
            title = { Text(asked.title.ifBlank { stringResource(CoreRes.string.ad_report) }) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    asked.options.forEach { option ->
                        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(MaterialTheme.shapes.small).clickable(enabled = !busy, role = Role.Button) { send(option) }.padding(vertical = Spacing.sm), contentAlignment = Alignment.CenterStart) {
                            Text(option.text, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onDone) { Text(stringResource(CoreRes.string.common_cancel)) } },
        )
    }
}

@Composable
private fun reportNotice(service: String): (AdReport?) -> String {
    val done = stringResource(CoreRes.string.ad_report_done, service)
    val noMore = stringResource(CoreRes.string.ad_report_no_more, service)
    val payment = stringResource(CoreRes.string.ad_report_needs_payment, service)
    val tooOld = stringResource(CoreRes.string.ad_report_too_old)
    val failed = stringResource(CoreRes.string.ad_report_failed, service)
    return { answer ->
        when (answer) {
            is AdReport.Ask, AdReport.Done -> done
            AdReport.NoMoreAds -> noMore
            AdReport.NeedsPayment -> payment
            AdReport.TooOld -> tooOld
            null -> failed
        }
    }
}

/** Calls [onWhole] while all of it can be seen in the window, and that is [counted]. */
private fun Modifier.onWholeOnScreen(counted: Boolean, onWhole: () -> Unit): Modifier = if (counted) onGloballyPositioned { if (it.isWhole) onWhole() } else this

private val LayoutCoordinates.isWhole: Boolean get() {
    val seen = boundsInWindow()
    return size.height > 0 && seen.height >= size.height - 1 && seen.width >= size.width - 1
}

private val AD_MAX = 560.dp
private val PICTURE_MAX = 240.dp
