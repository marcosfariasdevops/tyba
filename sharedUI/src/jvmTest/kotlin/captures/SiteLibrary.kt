package io.gitlab.marcosfariasdev.tyba.sharedui.captures

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ChannelCacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.publish
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.TemporalAdjusters

private const val SOURCE = "open.archive"
private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR
private const val STRIPS = 40
private const val STRIPS_A_YEAR = 5

/**
 * The library the home page's captures show, in [language] (en, pt or zh) and at the time [now]. Every work is in the public domain, and
 * [covers] holds the ones drawn for the page (`site/covers.mjs`).
 */
internal class SiteLibrary(private val language: String, private val covers: File, private val now: Long) {
    val serial = t("Les Vampires", "Les Vampires", "吸血鬼")
    val comic = t("Little Nemo in Slumberland", "Little Nemo no País dos Sonhos", "小尼莫梦乡历险")

    private val episodes = listOf(
        t("The Severed Head", "A cabeça cortada", "被砍下的头") to 33,
        t("The Ring That Kills", "O anel que mata", "杀人戒指") to 15,
        t("The Red Codebook", "O criptograma vermelho", "红色密码本") to 42,
        t("The Spectre", "O espectro", "幽灵") to 32,
        t("Dead Man's Escape", "A fuga do morto", "死者逃脱") to 38,
    )

    // An entry the page of each work shows without a scroll, not the one its Continue button may name
    val serialEntry = episodes.first().first
    val comicEntry = strip(12)

    private val serialFollow = follow("vampires", serial, "vampires", SubscriptionKind.SERIES)
    private val comicFollow = follow("nemo", comic, "nemo", SubscriptionKind.SERIES)
    private val cinema = follow("cinema", t("Silent Cinema Club", "Clube do Cinema Mudo", "默片俱乐部"), "harbor")
    private val books = follow("books", t("The Open Bookshelf", "Estante Aberta", "开放书架"), "alice")
    private val voices = follow("voices", t("Classics Read Aloud", "Clássicos em Voz Alta", "有声经典"), "sherlock")
    private val fables = follow("fables", t("A Fable a Day", "Uma Fábula por Dia", "每日寓言"), "aesop")
    private val piano = follow("piano", "Claude Debussy", "clair")

    suspend fun seed(graph: TestGraph) {
        graph.db.subscriptions().insertIgnore(listOf(serialFollow, comicFollow, cinema, books, voices, fables, piano))
        graph.publish(today() + yesterday())
        graph.db.tracked().upsert(tracked(serialFollow, ContentType.VIDEO, 2))
        graph.db.tracked().upsert(tracked(comicFollow, ContentType.COMIC, 11))
        graph.db.history().insertAll(history())
        install(graph)
    }

    private fun t(en: String, pt: String, zh: String) = when (language) {
        "pt" -> pt
        "zh" -> zh
        else -> en
    }

    private fun cover(name: String) = "file://" + File(covers, "$name.webp").absolutePath

    private fun url(id: String) = "https://example.org/$id"

    private fun follow(id: String, name: String, cover: String, kind: SubscriptionKind = SubscriptionKind.CHANNEL) = Subscription(SOURCE, id, name, avatar = cover(cover), addedAtMillis = now - 30 * DAY, lastRefreshMillis = now, kind = kind)

    private fun upload(from: Subscription, id: String, type: ContentType, title: String, cover: String, hours: Int, minutes: Double? = null, entry: EntryRef? = null) = FeedItem(
        SOURCE, id, from.creatorId, from.name, type, title, url(id), thumbnail = cover(cover), durationSeconds = minutes?.let { (it * 60).toLong() },
        publishedAtMillis = now - hours * HOUR, fetchedAtMillis = now - hours * HOUR, entry = entry,
    )

    private fun today() = listOf(
        upload(cinema, "moon", ContentType.VIDEO, t("A Trip to the Moon", "Viagem à Lua", "月球旅行记") + " (1902)", "moon", 1, 12.92),
        upload(comicFollow, "nemo-15", ContentType.COMIC, strip(15), "nemo1907", 2, entry = stripRef(15)),
        upload(serialFollow, "vampires-5", ContentType.VIDEO, episodes[4].first, "vampires", 3, 38.0, episodeRef(5)),
        upload(voices, "sherlock", ContentType.AUDIOBOOK, t("A Scandal in Bohemia", "Um escândalo na Boêmia", "波希米亚丑闻"), "sherlock", 4, 62.0),
        upload(cinema, "general", ContentType.VIDEO, t("The General", "A General", "将军号") + " (1926)", "general", 5, 75.0),
        upload(books, "alice", ContentType.BOOK, t("Alice's Adventures in Wonderland", "Alice no País das Maravilhas", "爱丽丝梦游仙境"), "alice", 6),
        upload(piano, "clair", ContentType.MUSIC, "Clair de lune", "clair", 7, 5.09),
        upload(fables, "fox", ContentType.PODCAST, t("The Fox and the Grapes", "A raposa e as uvas", "狐狸和葡萄"), "aesop", 8, 9.0),
    )

    private fun yesterday() = listOf(
        upload(cinema, "sea", ContentType.VIDEO, t("Rough Sea at Dover", "Mar agitado em Dover", "多佛的惊涛") + " (1895)", "harbor", 9, 0.7),
        upload(books, "moby", ContentType.BOOK, t("Moby-Dick", "Moby Dick", "白鲸"), "moby", 11),
        upload(voices, "oz", ContentType.AUDIOBOOK, t("The Wizard of Oz: The Cyclone", "O Mágico de Oz: o ciclone", "绿野仙踪：龙卷风"), "oz", 12, 21.0),
        upload(books, "time", ContentType.BOOK, t("The Time Machine", "A Máquina do Tempo", "时间机器"), "time", 14),
        upload(serialFollow, "vampires-4", ContentType.VIDEO, episodes[3].first, "vampires", 27, 32.0, episodeRef(4)),
        upload(comicFollow, "nemo-14", ContentType.COMIC, strip(14), "nemo1907", 28, entry = stripRef(14)),
    )

    private fun tracked(work: Subscription, type: ContentType, progress: Int) = TrackedWork(
        SOURCE, work.creatorId, type, work.name, url(work.creatorId), work.avatar, TrackStatus.CURRENT, null, progress, null,
        addedAtMillis = now - 60 * DAY, updatedAtMillis = now - DAY,
    )

    private fun history(): List<HistoryEntry> {
        val watched = (1..3).map { n ->
            val length = episodes[n - 1].second * 60_000L
            HistoryEntry(
                SOURCE, "vampires-$n", ContentType.VIDEO, episodes[n - 1].first, url("vampires-$n"), positionMillis = if (n == 3) 1_080_000 else length,
                durationMillis = length, finished = n < 3, lastWatchedAtMillis = now - (5 - n) * DAY, entry = episodeRef(n),
            )
        }
        val read = (1..11).map { n ->
            HistoryEntry(
                SOURCE, "nemo-$n", ContentType.COMIC, strip(n), url("nemo-$n"), positionMillis = if (n == 11) 3 else 7, durationMillis = 8,
                finished = n < 11, lastWatchedAtMillis = now - (14 - n) * DAY, entry = stripRef(n),
            )
        }
        return watched + read + HistoryEntry(SOURCE, "moon", ContentType.VIDEO, "moon", url("moon"), positionMillis = 410_000, durationMillis = 775_000, lastWatchedAtMillis = now - HOUR)
    }

    private fun episodeRef(n: Int) = EntryRef("vampires", serial, "s1", 1, n.toDouble())

    private fun year(n: Int) = (n - 1) / STRIPS_A_YEAR + 1

    private fun stripRef(n: Int) = EntryRef("nemo", comic, "v${year(n)}", year(n), n.toDouble())

    /** The Sunday strip [n] came out: the comic began on 15 October 1905, and each later year here starts with its first Sundays. */
    private fun strip(n: Int): String {
        val first = if (year(n) == 1) LocalDate.of(1905, 10, 15) else LocalDate.of(1904 + year(n), 1, 1)
        return first.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)).plusWeeks((n - 1L) % STRIPS_A_YEAR).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
    }

    // why: the cache draws the pages at once and the source answers with the same, as in ScreenshotTest
    private suspend fun install(graph: TestGraph) {
        val works = listOf(Triple("vampires", serialJson(), serialSections()), Triple("nemo", comicJson(), comicSections()))
        for ((id, series, sections) in works) {
            (sections.mapKeys { "season:${it.key}" } + ("series" to series)).forEach { (key, json) -> graph.db.channelCache().put(ChannelCacheEntry(SOURCE, id, key, json, now)) }
        }
        val json = works.joinToString(",") { (id, series, sections) -> "\"$id\": { series: $series, sections: {${sections.entries.joinToString(",") { (key, items) -> "\"$key\": $items" }}} }" }
        val code = "const works = {$json}; globalThis.extension = { async series(id) { return works[id].series; }, async section(id, section) { return works[id].sections[section]; } };"
        val manifest = """{"id":"$SOURCE","name":"${t("Open Archive", "Acervo Aberto", "开放档案馆")}","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["example.org"],"capabilities":["detail"]}"""
        graph.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("example.org"))
    }

    private fun serialJson(): String {
        val about = t("A reporter follows a gang of thieves through the rooftops of Paris.", "Um repórter persegue uma quadrilha de ladrões pelos telhados de Paris.", "一名记者在巴黎的屋顶上追踪一伙盗贼。")
        val genres = """["${t("Crime", "Crime", "犯罪")}","${t("Silent film", "Cinema mudo", "默片")}"]"""
        return """{"id":"vampires","title":"$serial","url":"${url("vampires")}","type":"video","poster":"${cover("vampires")}","year":1915,"genres":$genres,"creator":{"id":"feuillade","name":"Louis Feuillade"},"description":"$about","sections":[{"id":"s1","title":"${t("Season 1", "Temporada 1", "第 1 季")}","number":1,"entryCount":${episodes.size}}]}"""
    }

    private fun serialSections() = mapOf(
        "s1" to episodes.withIndex().joinToString(",", """{"items":[""", "]}") { (i, episode) ->
            val (title, minutes) = episode
            """{"id":"vampires-${i + 1}","type":"video","title":"$title","url":"${url("vampires-${i + 1}")}","thumbnail":"${cover("vamp${i + 1}")}","durationSeconds":${minutes * 60},"entry":{"seriesId":"vampires","seriesTitle":"$serial","sectionId":"s1","section":1,"number":${i + 1}}}"""
        },
    )

    private fun comicJson(): String {
        val about = t(
            "Every night a boy sets out for the kingdom of dreams, and every morning he wakes up on the floor.",
            "Toda noite um menino parte para o reino dos sonhos, e toda manhã acorda no chão.",
            "每天夜里，男孩都前往梦之国；每天早晨，他都在地板上醒来。",
        )
        val genres = """["${t("Fantasy", "Fantasia", "奇幻")}","${t("Adventure", "Aventura", "冒险")}"]"""
        val years = (1..year(STRIPS)).joinToString(",") { v -> """{"id":"v$v","title":"${1904 + v}","number":$v,"entryCount":$STRIPS_A_YEAR,"thumbnail":"${cover("nemo${1904 + v}")}"}""" }
        return """{"id":"nemo","title":"$comic","url":"${url("nemo")}","type":"comic","sectionLabel":"volume","poster":"${cover("nemo")}","year":1905,"genres":$genres,"creator":{"id":"mccay","name":"Winsor McCay"},"description":"$about","sections":[$years]}"""
    }

    private fun comicSections() = (1..STRIPS).groupBy(::year).entries.associate { (v, strips) ->
        "v$v" to strips.joinToString(",", """{"items":[""", "]}") { n ->
            """{"id":"nemo-$n","type":"comic","title":"${strip(n)}","url":"${url("nemo-$n")}","entry":{"seriesId":"nemo","seriesTitle":"$comic","sectionId":"v$v","section":$v,"number":$n}}"""
        }
    }
}
