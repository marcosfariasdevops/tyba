package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout

/** What a test sees the page do; one count or value per callback, so a test can tell that two of them stay apart. */
internal class DetailCalls {
    val made = mutableListOf<String>()

    fun on(name: String): () -> Unit = { made += name }
}

internal const val RICH_TITLE = "The Lantern Street Chronicles: A Very Long Title That Needs More Than One Line Of A Phone"

/** A work with everything known; [cover] and [banner] are images a golden can load. */
internal fun richDetail(
    links: LinkEvents,
    calls: DetailCalls = DetailCalls(),
    rating: ContentRating? = ContentRating.SAFE,
    followed: Boolean = true,
    cover: String? = null,
    banner: String? = null,
    art: DetailArt? = null,
) = DetailModel(
    identity = DetailIdentity(
        title = RICH_TITLE,
        source = "t.ext",
        art = art ?: DetailArt.Cover(listOfNotNull(cover), ContentType.COMIC, CardShape.PORTRAIT, onOpen = calls.on("cover")),
        rating = rating,
        sourceName = "Fixture Comics",
        creators = listOf(DetailCreator("Ada Inkwell", calls.on("creator")), DetailCreator("Bo Penciller")),
        type = ContentType.COMIC,
        year = 2019,
        status = PublicationStatus.ONGOING,
        originalTitle = "Rua da Lanterna",
        banner = banner,
    ),
    actions = DetailActions(
        primary = DetailPrimary.Ready(DetailStep.CONTINUE, ContentType.COMIC, "Ch. 4", "12:30", onClick = calls.on("primary")),
        save = DetailSave("Reading", onClick = calls.on("save")),
        follow = DetailFollow(followed, { calls.made += "follow $it" }, DetailBell(NotifyMode.DEFAULT, { calls.made += "bell $it" }, true) { calls.made += "inbox $it" }),
        secondary = listOf(DetailAction("Download chapters", Icons.Default.Download, onClick = calls.on("download"))),
        overflow = listOf(DetailAction("Change cover", Icons.Default.Image, onClick = calls.on("change cover"))),
    ),
    progress = DetailProgress(3, 12, EntryTerm.CHAPTER),
    about = DetailAbout(
        synopsis = DetailSynopsis("A lamplighter finds a street that is on no map, and the people who live there would like it to stay that way.\n\nCollected from the weekly run.", LinkContext("t.ext"), links, NoMenu) {},
        facts = listOf(DetailFact(DetailFactKind.ENTRIES, "12 chapters"), DetailFact(DetailFactKind.LANGUAGES, "English, Portuguese")),
        tags = listOf(DetailTag("Mystery", calls.on("tag")), DetailTag("Slice of life", calls.on("tag")), DetailTag("Full colour")),
        myTags = listOf("rainy days"),
        libraryEntry = { Text("Score 8 of 10") },
        onOpenSource = calls.on("source"),
        tagKind = DetailFactKind.GENRES,
    ),
)

/** A work whose source gave a title and nothing else. */
internal fun sparseDetail() = DetailModel(
    identity = DetailIdentity("Untitled zine", "t.ext", DetailArt.Cover(emptyList(), ContentType.COMIC, CardShape.PORTRAIT)),
)

/** [count] plain rows named "Row n", or as many [loading] ones, under tabs of their own with [sections]; [onRating] gets the rating the page hands them. */
internal fun rows(count: Int = 40, sections: DetailSections? = null, loading: Boolean = false, onRating: (ContentRating?) -> Unit = {}) = DetailContents(
    "Chapters",
    { gridLayout(FeedDensity.LIST, it) },
    { layout, rating ->
        onRating(rating)
        items(count, key = { "row-$it" }, span = { GridItemSpan(maxLineSpan) }) { Text("Row ${it + 1}", Modifier.padding(horizontal = layout.inset, vertical = 16.dp)) }
    },
    sections,
    loading,
)
