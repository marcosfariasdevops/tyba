package io.gitlab.marcosfariasdev.tyba.testing

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.declineArchiveOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.openRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.signedMessage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZonesSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemeMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemeModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemePalette
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemePalettePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.VideoCategoriesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Watch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.addBookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.addToPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.builtinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.clearQueue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.createGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.createPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.enqueue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.recordProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.recordWatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setCategoryHidden
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toggleBuiltin
import org.bouncycastle.math.ec.rfc8032.Ed25519
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.security.SecureRandom
import java.util.Base64
import javax.imageio.ImageIO

private const val HOUR = 3_600_000L

/** The prefix of the page image URLs in the fake-channel bundle; [Showcase.fixtureExtensions] swaps it for the generated files. */
internal const val COMIC_PAGES_URL = "https://fake-channel.example.com/comic/"

/** The same for the fake-sources "comics" mirror. */
internal const val MIRROR_PAGES_URL = "https://fake-sources.example.com/comic/"

/** Eight gradient thumbnails and their square crops, written into [dir] so cards and covers render without the network. */
public class Thumbs(public val dir: File) {
    init {
        dir.mkdirs()
        val colors = listOf(0x7B2FF7 to 0xF107A3, 0x0F2027 to 0x2C5364, 0xFF512F to 0xDD2476, 0x11998E to 0x38EF7D, 0xF2994A to 0xF2C94C, 0x4568DC to 0xB06AB3, 0x232526 to 0x414345, 0xEB3349 to 0xF45C43)
        colors.forEachIndexed { i, (a, b) ->
            val img = BufferedImage(320, 180, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            g.paint = GradientPaint(0f, 0f, java.awt.Color(a), 320f, 180f, java.awt.Color(b))
            g.fillRect(0, 0, 320, 180)
            g.dispose()
            ImageIO.write(img, "png", File(dir, "t$i.png"))
            // podcast cover art is square
            ImageIO.write(img.getSubimage(70, 0, 180, 180), "png", File(dir, "s$i.png"))
        }
    }

    public fun thumb(i: Int): String = "file://" + File(dir, "t${i % 8}.png").absolutePath
    public fun square(i: Int): String = "file://" + File(dir, "s${i % 8}.png").absolutePath
}

/**
 * The page images of the fake-channel comics, written into [dir] so the reader loads them without the network. Sizes match the ones the
 * fixture bundle declares: portrait pages (1000x1500), a smaller one, a double-page spread, a tall strip (800x12000) and its tail.
 * A page shows its number as that many bars (no fonts needed), and the strip has a mark every 1000 px.
 */
public class ComicPages(public val dir: File) {
    private val sizes = mapOf(
        "page-1" to (1000 to 1500), "page-2" to (1000 to 1500), "page-3" to (1000 to 1500), "page-4" to (1000 to 1500), "page-5" to (1000 to 1500), "page-6" to (1000 to 1500),
        "small" to (900 to 1400), "spread" to (2000 to 1500), "strip" to (800 to 12000), "tail" to (800 to 1600),
    )

    init {
        dir.mkdirs()
        sizes.entries.forEachIndexed { i, (name, size) ->
            val (w, h) = size
            val file = File(dir, "$name.png")
            if (file.exists()) return@forEachIndexed
            val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            val hue = (i * 0.11f) % 1f
            g.paint = GradientPaint(0f, 0f, java.awt.Color.getHSBColor(hue, 0.35f, 0.95f), 0f, h.toFloat(), java.awt.Color.getHSBColor(hue, 0.8f, 0.55f))
            g.fillRect(0, 0, w, h)
            g.color = java.awt.Color.BLACK
            g.drawRect(2, 2, w - 5, h - 5)
            val bars = name.substringAfter("page-", "").toIntOrNull() ?: 0
            for (b in 0 until bars) g.fillRect(60 + b * 90, 60, 50, 200)
            if (name == "strip") for (y in 0 until h step 1000) g.fillRect(0, y, w / 3, 12)
            if (name == "spread") g.fillRect(w / 2 - 4, 0, 8, h)
            g.dispose()
            ImageIO.write(img, "png", file)
        }
    }
}

/**
 * A populated library of made-up channels and uploads, as of [now]: each property is one [Scenario], and [all] seeds them in order.
 * The rows are fixed, so a screen shot from it only changes when the screen does.
 */
public class Showcase(private val thumbs: Thumbs, private val now: Long = System.currentTimeMillis()) {
    private val names = listOf(
        "fake-tube" to listOf("Linus Tech Notes", "Retro Bytes", "The Compiler Hour", "Mountain Daily", "Pixel Kitchen", "Quiet Engineering"),
        "fake-live" to listOf("Night Owl Radio TV", "Speedrun Arena", "Chess After Dark"),
        RSS_SOURCE to listOf("Slow Software Podcast", "Deep Dive Audio", "Weekly Changelog"),
    )
    public val subs: List<Subscription> = names.flatMap { (src, ns) -> ns.mapIndexed { i, n -> Subscription(src, "$src-$i", n, "https://example.com/$src/$i", null, now - 30 * 24 * HOUR, now - HOUR) } }

    /** Served by the signed fake-channel extension that [fixtureExtensions] installs. */
    public val channel: Subscription = Subscription("fake-channel", "fc-full", "Fake Channel", "https://fake-channel.example.com/c/fc-full", null, now - 5 * 24 * HOUR, now - HOUR)
    private val groups = listOf("Retro" to setOf("fake-tube-1", "fake-tube-2", "fake-live-1", "fc-full"), "Podcasts" to setOf("rss-0", "rss-1", "rss-2"), "Night shift" to setOf("fake-live-0", "fake-live-2"))
    private val categories = listOf("Science & Technology", "Gaming", "Music", "Education", "Entertainment", "Science & Technology", "Travel & Events", "Howto & Style")

    public val items: List<FeedItem> = run {
        val titles = listOf(
            "Why our build takes 40 minutes and what we did about it",
            "Short",
            "A genuinely very long title that keeps going to see how two lines wrap and truncate in the list row: part 2 of 14",
            "Rebuilding a 1987 home computer from scratch",
            "Live: late night coding session",
            "Episode 112: the cost of abstractions",
            "Kotlin 2.4 in five minutes",
            "Trail report: Alps in November",
        )
        val musicTitles = listOf("Neon Harbor - Slow Tide (Official Audio)", "Paper Lanterns - Northbound", "Velvet Static - 3AM Drive")
        val types = listOf(ContentType.VIDEO, ContentType.MUSIC, ContentType.VIDEO, ContentType.VIDEO, ContentType.LIVE, ContentType.PODCAST, ContentType.VIDEO, ContentType.VIDEO)
        (0 until 40).map { i ->
            val s = subs[(i * 5) % subs.size]
            val t = if (s.source == RSS_SOURCE) {
                ContentType.PODCAST
            } else if (s.source == "fake-live" && i % 3 == 0) {
                ContentType.LIVE
            } else {
                types[i % types.size].let { if (it == ContentType.PODCAST) ContentType.VIDEO else it }
            }
            FeedItem(
                s.source, "i$i", s.creatorId, s.name, t, if (t == ContentType.MUSIC) musicTitles[(i / 8) % musicTitles.size] else titles[i % titles.size] + if (i >= 8) " #${i / 8 + 1}" else "", "https://example.com/v/$i",
                if (t == ContentType.PODCAST || t == ContentType.MUSIC) thumbs.square(i) else thumbs.thumb(i),
                if (t == ContentType.LIVE) {
                    null
                } else if (t == ContentType.MUSIC) {
                    214L
                } else {
                    listOf(95L, 612L, 1822L, 3725L, 7260L, 45L)[i % 6]
                },
                now - (i * 3L + 1) * HOUR, now,
                membersOnly = i % 7 == 3 && t != ContentType.PODCAST,
            )
        }
    }

    /** Twelve channels over three sources plus [channel], in three groups. */
    public val subscriptions: Scenario = Scenario { f ->
        // why: Library's subscribe and import fetch uploads or stamp the time added, and these rows keep theirs
        f.db.subscriptions().insertIgnore(subs + channel)
        groups.forEach { (n, ids) -> f.library.createGroup(n, members = (subs + channel).filter { it.creatorId in ids }.map { it.key }) }
    }

    /** Forty uploads with source categories, a category group per category with Travel & Events hidden, and per-video categories on. */
    public val feed: Scenario = Scenario { f ->
        val db = f.db
        // why: no Library API stores uploads, categories or category groups; refresh and categorizing fetch them
        db.feed().upsertAll(items)
        items.forEachIndexed { i, it -> if (it.source != RSS_SOURCE) db.itemCategories().put(ItemCategory(it.source, it.itemId, categories[i % categories.size])) }
        subs.forEachIndexed { i, s -> if (s.source != RSS_SOURCE) db.subscriptions().setCategory(s.source, s.creatorId, categories[i % categories.size]) }
        subs.filter { it.source != RSS_SOURCE }.groupBy { categories[subs.indexOf(it) % categories.size] }.entries.forEachIndexed { i, (c, ofCategory) ->
            val id = db.groups().insert(Group(name = c, position = groups.size + i, autoCategory = c))
            db.groups().addMembers(ofCategory.map { GroupMember(id, it.source, it.creatorId) })
        }
        f.library.setCategoryHidden("Travel & Events", true)
        f.library.set(VideoCategoriesPref, true)
        f.library.declineArchiveOffer()
    }

    /** Likes, dislikes, Watch later, three playlists of the user's and one synced from fake-channel. */
    public val playlists: Scenario = Scenario { f ->
        val lib = f.library
        lib.toggleBuiltin(BuiltinPlaylist.LIKED, items[20].toPlayItem())
        lib.toggleBuiltin(BuiltinPlaylist.DISLIKED, items[21].toPlayItem())
        lib.toggleBuiltin(BuiltinPlaylist.DISLIKED, items[22].toPlayItem())
        items.drop(23).take(5).forEach { lib.toggleBuiltin(BuiltinPlaylist.LIKED, it.toPlayItem()) }
        lib.builtinPlaylist(BuiltinPlaylist.WATCH_LATER).id.let { wl -> items.drop(28).take(7).forEach { lib.addToPlaylist(wl, it.toPlayItem()) } }
        lib.createPlaylist("Retro computing").let { p -> listOf(3, 11, 19, 27, 35, 2, 10).forEach { lib.addToPlaylist(p, items[it].toPlayItem()) } }
        lib.createPlaylist("Podcasts to finish").let { p -> items.filter { it.type == ContentType.PODCAST }.take(4).forEach { lib.addToPlaylist(p, it.toPlayItem()) } }
        lib.createPlaylist("Empty for later")
        // why: addSyncedPlaylist fetches the remote playlist
        f.db.playlists().insert(Playlist(name = "Synced starters", createdAtMillis = now, remoteSource = "fake-channel", remoteId = "starters", syncedAtMillis = now)).let { p ->
            f.db.playlists().insertEntries(listOf(4, 12, 20).mapIndexed { i, n -> items[n].let { PlaylistEntry(p, it.source, it.itemId, it.type, it.title, it.url, it.creatorId, it.creatorName, it.thumbnail, it.durationSeconds, i, now) } })
        }
    }

    /** History with finished, partial and older entries, and a week of uneven watch sessions. */
    public val history: Scenario = Scenario { f ->
        items.take(6).forEachIndexed { i, it ->
            val dur = (it.durationSeconds ?: 600) * 1000
            f.at(now - i * 5 * HOUR) { recordProgress(it.toPlayItem(), if (i % 2 == 0) dur else dur / 3, dur, live = false) }
        }
        // why: comic chapters between the videos, so History shows its 2:3 covers beside 16:9 frames
        fun chapter(series: String, name: String, n: Int, thumb: Int) = PlayItem(
            "fake-channel", "$series-c$n", ContentType.COMIC, "Chapter $n", "https://fake-channel.example.com/comic/$series/$n", "fc-full", "Fake Channel",
            thumbs.thumb(thumb), entry = EntryRef(series, name, "v1", 1, n.toDouble()),
        )
        listOf(1, 2, 3).forEach { n -> f.at(now - (11 * HOUR + n * 600_000)) { recordProgress(chapter("cm1", "Fixture Comic", n, 5), 12, 24, live = false) } }
        f.at(now - 21 * HOUR) { recordProgress(chapter("cm2", "Fixture Webtoon", 4, 3), 12, 24, live = false) }
        items.drop(6).take(4).forEachIndexed { i, it -> f.at(now - (30 + i * 20) * HOUR) { recordProgress(it.toPlayItem(), 120_000, 900_000, live = false) } }
        items.take(12).forEachIndexed { i, it ->
            repeat(1 + i % 3) { k ->
                val start = now - ((i * 13 + k * 29) % 7) * 24 * HOUR - k * HOUR
                f.at(start + 3_000_000) { recordWatch(it.toPlayItem(), start, (10 + (i * 17 + k * 11) % 50) * 60_000L) }
            }
        }
    }

    /** Bookmarks on the three items of Retro Bytes (the newest), two of Linus Tech Notes and three of other channels, some with notes. */
    public val bookmarks: Scenario = Scenario { f ->
        val notes = listOf("Best explanation of the idea", null, "Recipe starts here", "The bug shows up", null, "Quote for the essay", "Benchmark table", null)
        val counts = listOf(2, 1, 2, 1, 3, 4, 2, 3)
        listOf(3, 9, 7, 0, 24, 29, 17, 5).forEachIndexed { n, i ->
            val p = items[i].toPlayItem()
            val length = (p.durationSeconds ?: 3600L) * 1000
            val count = counts[n]
            repeat(count) { k -> f.at(now - (8 - n) * HOUR - k) { addBookmark(p, length * (k + 1) / (count + 1), notes[(i + k * 3) % notes.size]) } }
        }
    }

    public val queue: Scenario = Scenario { f -> items.drop(10).take(4).forEach { f.library.enqueue(it.toPlayItem()) } }

    /** One download per state, manual and archive, one pinned, one audio-only and one running with no known size. */
    public val downloads: Scenario = Scenario { f ->
        val states = listOf(DownloadStatus.DONE, DownloadStatus.RUNNING, DownloadStatus.QUEUED, DownloadStatus.PAUSED, DownloadStatus.FAILED, DownloadStatus.MISSING, DownloadStatus.DONE, DownloadStatus.RUNNING)
        // why: DownloadManager starts a download as it adds it; these rows hold a state mid-way
        states.forEachIndexed { i, st ->
            val it = items[14 + i]
            f.db.downloads().upsert(
                DownloadEntry(
                    it.source, it.itemId, it.type, it.title, it.url, it.creatorId, it.creatorName, it.thumbnail, it.durationSeconds,
                    if (i % 2 == 0) DownloadKind.MANUAL else DownloadKind.ARCHIVE, st, audioOnly = i == 6, pinned = i == 0,
                    path = if (st == DownloadStatus.DONE) "/home/user/.local/share/tyba/downloads/${it.itemId}.mkv" else null,
                    sizeBytes = if (st == DownloadStatus.DONE) 480_000_000L else 0, downloadedBytes = if (st == DownloadStatus.RUNNING || st == DownloadStatus.PAUSED) 150_000_000L else 0,
                    totalBytes = if (i == 7) null else 400_000_000L, error = if (st == DownloadStatus.FAILED) "HTTP 503" else null, createdAtMillis = now - i * HOUR,
                    completedAtMillis = if (st == DownloadStatus.DONE) now - i * HOUR else null,
                ),
            )
        }
        // why: chapters of the two fake-channel comics in mixed states, so Downloads shows its comics shelf and a series' detail
        listOf(
            Triple("cm1", "v1", 2.0) to DownloadStatus.DONE,
            Triple("cm1", "v1", 3.0) to DownloadStatus.DONE,
            Triple("cm1", "v2", 10.0) to DownloadStatus.RUNNING,
            Triple("cm1", "v2", 10.5) to DownloadStatus.QUEUED,
            Triple("cm1", "v2", 11.0) to DownloadStatus.FAILED,
            Triple("cm2", "w1", 1.0) to DownloadStatus.DONE,
            Triple("cm2", "w1", 2.0) to DownloadStatus.PAUSED,
        ).forEachIndexed { i, (ref, st) ->
            val (series, section, n) = ref
            val number = if (n % 1.0 == 0.0) n.toLong().toString() else n.toString()
            val id = "$series-c$number"
            val done = st == DownloadStatus.DONE
            f.db.downloads().upsert(
                DownloadEntry(
                    "fake-channel", id, ContentType.COMIC, "Chapter $number", "https://fake-channel.example.com/comic/$series/$number", "fc-full", "Fake Channel",
                    thumbs.thumb(if (series == "cm1") 5 else 3), kind = DownloadKind.MANUAL, status = st,
                    path = if (done) "/home/user/.local/share/tyba/downloads/$id" else null, sizeBytes = if (done) 42_000_000L else 0,
                    pagesDone = when (st) {
                        DownloadStatus.DONE -> 24
                        DownloadStatus.RUNNING -> 9
                        DownloadStatus.PAUSED -> 5
                        else -> 0
                    },
                    pageCount = if (st == DownloadStatus.QUEUED || st == DownloadStatus.FAILED) null else 24,
                    error = if (st == DownloadStatus.FAILED) "HTTP 503" else null, createdAtMillis = now - (10 + i) * HOUR, completedAtMillis = if (done) now - (10 + i) * HOUR else null,
                    entry = EntryRef(series, if (series == "cm1") "Fixture Comic" else "Fixture Webtoon", section, if (section == "v2") 2 else 1, n),
                ),
            )
        }
    }

    /** A repo with Fake Tube and Fake Live installed (not runnable); Fake Live allows user domains and has two mirrors. */
    public val extensions: Scenario = Scenario { f ->
        val repo = "https://extensions.example.org/index.json"
        // why: Library installs only what it fetches from a repo
        f.db.extensions().insertRepos(listOf(Repo(repo, Base64.getEncoder().encodeToString(ByteArray(32) { it.toByte() }), now - 20 * 24 * HOUR)))
        listOf("fake-tube" to "Fake Tube", "fake-live" to "Fake Live").forEach { (id, n) ->
            val m = """{"id":"$id","name":"$n","version":"1.2.0","minApi":"2.0.0","audience":"general","domains":["$id.example.com"],${if (id == "fake-live") "\"userDomains\":true," else ""}"capabilities":["search","feed","streams","detail"]}"""
            f.db.extensions().upsertInstalled(InstalledExtension(id, repo, n, "1.2.0", m, "", "sig", now - 10 * 24 * HOUR))
            f.db.extensions().addGrants(listOf(Grant(id, "$id.example.com")))
            if (id == "fake-live") f.db.extensions().addGrants(listOf(Grant(id, "mirror-one.example.net"), Grant(id, "mirror-two.example.net")))
        }
    }

    /** The runnable fake-channel and fake-sources extensions from [fixtures] (harness/fixtures), each signed with a throwaway key under its own repo. */
    public fun fixtureExtensions(fixtures: File, comicDir: File = Files.createTempDirectory("tyba-comic").toFile()): Scenario = Scenario { f ->
        // why: the fake-channel comic pages are https URLs in the bundle (so its recordings stay portable); here they become the generated local files
        val comics = "file://" + ComicPages(comicDir).dir.absolutePath + "/"
        suspend fun install(id: String, name: String, repoUrl: String) {
            val dir = File(fixtures, id)
            val manifest = File(dir, "manifest.json").readBytes()
            val bundle = File(dir, "dist/index.js").readText().replace(COMIC_PAGES_URL, comics).replace(MIRROR_PAGES_URL, comics).toByteArray()
            val secret = ByteArray(Ed25519.SECRET_KEY_SIZE).also { Ed25519.generatePrivateKey(SecureRandom(), it) }
            val public = ByteArray(Ed25519.PUBLIC_KEY_SIZE).also { Ed25519.generatePublicKey(secret, 0, it, 0) }
            val msg = signedMessage(manifest, bundle)
            val sig = ByteArray(Ed25519.SIGNATURE_SIZE).also { Ed25519.sign(secret, 0, msg, 0, msg.size, it, 0) }
            val b64 = Base64.getEncoder()
            // why: Library installs only what it fetches from a repo
            f.db.extensions().insertRepos(listOf(Repo(repoUrl, b64.encodeToString(public), now - 20 * 24 * HOUR)))
            f.db.extensions().upsertInstalled(InstalledExtension(id, repoUrl, name, "1.0.0", manifest.decodeToString(), bundle.decodeToString(), b64.encodeToString(sig), now - 10 * 24 * HOUR))
        }
        install("fake-channel", "Fake Channel", "https://fixtures.example.org/index.json")
        install("fake-sources", "Fake Sources", "https://fixtures-sources.example.org/index.json")
        checkNotNull(f.library.openRuntime("fake-channel")) { "fake-channel is not installed" }.use { check(it.creator("fc-full").tabs.size == 5) }
    }

    /** Every scenario above, in the order they build on each other. */
    public fun all(fixtures: File, comicDir: File = Files.createTempDirectory("tyba-comic").toFile()): Scenario = subscriptions + feed + playlists + history + bookmarks + queue + downloads + extensions + fixtureExtensions(fixtures, comicDir)

    public companion object {
        /** A fixed palette and dark mode, so shots do not change with the host's accent or light/dark setting, and the reader's tap-zones overlay already shown, so it does not cover the first page. */
        public val stableLook: Scenario = Scenario { f ->
            f.library.set(TapZonesSeenPref, true)
            f.library.set(ThemePalettePref, ThemePalette.TYBA)
            f.library.set(ThemeModePref, ThemeMode.DARK)
        }

        /** Audio-only playback over a queue of six music tracks, for the music player. */
        public fun musicQueue(thumbs: Thumbs): Scenario = Scenario { f ->
            f.library.set(io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioOnlyPref, true)
            f.library.clearQueue()
            listOf("Paper Lanterns" to "Kite Season", "Glasshouse" to "Mira Vale", "Low Orbit" to "Neon Harbor", "Saltwater Radio" to "The Quiet Fleet", "Northbound" to "Kite Season", "Amber Hours" to "Mira Vale")
                .forEachIndexed { i, (t, a) -> f.library.enqueue(PlayItem("rss", "q$i", ContentType.MUSIC, t, "https://x/q$i", "a$i", a, thumbs.square(i + 2), 180L + i * 17)) }
        }
    }
}
