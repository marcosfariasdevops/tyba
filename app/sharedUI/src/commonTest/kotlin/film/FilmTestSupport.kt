package io.gitlab.marcosfariasdev.tyba.sharedui.film

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FilmRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitlesChangesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testItemActions
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking

/** The film page's ViewModel of [route] over [graph], as Koin builds it at the destination: the route is its Koin parameter, [handle] its entry's saved state; [tracking] stands in for its library. */
internal fun testFilmViewModel(graph: TestGraph, route: FilmRoute, handle: SavedStateHandle = SavedStateHandle(), tracking: TrackingRepository = graph.tracking): FilmViewModel = FilmViewModel(
    graph.browse,
    tracking,
    graph.history,
    ItemStatusUseCase(graph.history, graph.artwork, graph.queueRepository),
    testItemActions(graph),
    InstalledSourcesUseCase(graph.extensions, graph.prefs, graph.get()),
    TitlesChangesUseCase(graph.titles),
    LinkTrustUseCase(graph.linkResolver, graph.gatekeeper),
    graph.prefs,
    route,
    handle,
)

/** The film "h" as a card of [FILM_SOURCE] knows it. */
internal val harborRoute = FilmRoute(FILM_SOURCE, "h", "Harbor", "https://f.test/h", marked = true)

internal const val FILM_SOURCE = "f.ext"

// why: no artwork URLs, so no test outside the App creates Coil's singleton loader before the App's tests set theirs
private const val FILMS = """
const film = (id, title, more) => ({ id, type: "video", title, url: "https://f.test/" + id, kind: "work", ...more });
globalThis.extension = { async detail(id) { return {
  item: film(id, "Harbor", { durationSeconds: 6720, publishedAtMillis: 1609459200000 }), description: "A mapmaker goes home.", year: 2021, genres: ["Drama", "Mystery"],
  related: [film("u", "Under Snow", { durationSeconds: 7860, publishedAtMillis: 1483228800000 })] }; } };"""

/** A source whose film turns out to be for adults. */
internal const val ADULT_FILM = """
globalThis.extension = { async detail(id) { return { item: { id, type: "video", title: "Harbor", url: "https://f.test/" + id, kind: "work", contentRating: "erotica" }, description: "A mapmaker goes home." }; } };"""

/** A library with a source of films, or one whose source says [code] of them. */
internal fun filmGraph(code: String = FILMS): TestGraph = testGraph().also { graph ->
    val manifest = """{"id":"$FILM_SOURCE","name":"My server","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["f.test"],"capabilities":["detail"]}"""
    runBlocking { graph.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("f.test")) }
}
