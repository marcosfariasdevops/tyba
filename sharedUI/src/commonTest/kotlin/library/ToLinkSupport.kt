package io.gitlab.marcosfariasdev.tyba.sharedui.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingFind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph

/** A source of comics and series that finds "Static Nine", a series of 2024 with 12 episodes, by any search. */
internal suspend fun TestGraph.installShelf(source: String, name: String) {
    val site = "$source.test"
    val code = """
const series = { id: "s9", title: "Static Nine", url: "https://$site/s9", type: "video", year: 2024, sections: [{ id: "1", title: "", number: 1, entryCount: 12 }] };
globalThis.extension = {
  async series() { return series; },
  async search() { return { items: [{ id: "s9", type: "video", title: "Static Nine", url: "https://$site/s9", kind: "series" }, { id: "c9", type: "comic", title: "Static Nine, the comic", url: "https://$site/c9", kind: "series" }] }; },
};"""
    val manifest = """{"id":"$source","name":"$name","version":"1.0.0","minApi":"2.0.0","audience":"general","types":["video","comic"],"domains":["$site"],"capabilities":["detail","search"]}"""
    extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf(site))
}

internal fun waitingWork(id: String, title: String, type: ContentType = ContentType.VIDEO) = PendingWork(
    id,
    "MyAnimeList",
    type,
    title,
    status = TrackStatus.CURRENT,
    score = 80,
    progress = 5,
    total = 12,
    startedOn = "2026-05-03",
    addedAtMillis = 1,
    updatedAtMillis = 1,
)

internal fun findOf(work: String, source: String, title: String, type: ContentType = ContentType.VIDEO, rating: ContentRating? = null) = PendingFind(work, source, "$source-$work", title, "https://$source.test/$work", type = type, evidence = "mal", year = 2020, entries = 12, contentRating = rating)

/** Two sources, a comic both have, a series one has, and a series that none has. */
internal suspend fun TestGraph.seedToLink() {
    installShelf("harbor.shows", "Harbor Shows")
    installShelf("pier.archive", "Pier Archive")
    db.pendingWorks().upsertAll(listOf(waitingWork("a", "Lantern Street", ContentType.COMIC), waitingWork("b", "Kami no Tsuki"), waitingWork("c", "Static Nine")))
    db.pendingFinds().insertAll(
        listOf(
            findOf("a", "harbor.shows", "Lantern Street", ContentType.COMIC),
            findOf("a", "pier.archive", "Lantern St.", ContentType.COMIC),
            findOf("b", "harbor.shows", "Paper Moon Station"),
        ),
    )
}
