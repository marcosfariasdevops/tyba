package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.SentimentVerySatisfied
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.TheaterComedy
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipSegment
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalExtensionTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RowChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.chipInspectable
import io.gitlab.marcosfariasdev.tyba.sharedui.core.icon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cat_activism
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cat_animals
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cat_art
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cat_comedy
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cat_education
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cat_entertainment
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cat_film
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cat_food
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cat_gaming
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cat_howto
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cat_kids
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cat_music
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cat_news
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cat_people
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cat_sports
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cat_tech
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cat_travel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cat_vehicles
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_channels
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.label
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// why: sources name categories their own way (YouTube "Pets & Animals", PeerTube "Animals"), so a kind matches by word
internal enum class CategoryKind(val icon: ImageVector, val label: StringResource, vararg val words: String) {
    TECH(Icons.Outlined.Memory, Res.string.cat_tech, "science", "technology", "tech"),
    GAMING(Icons.Outlined.SportsEsports, Res.string.cat_gaming, "gaming", "games", "game"),
    MUSIC(Icons.Outlined.MusicNote, Res.string.cat_music, "music"),
    EDUCATION(Icons.Outlined.School, Res.string.cat_education, "education"),
    COMEDY(Icons.Outlined.SentimentVerySatisfied, Res.string.cat_comedy, "comedy"),
    ENTERTAINMENT(Icons.Outlined.TheaterComedy, Res.string.cat_entertainment, "entertainment"),
    NEWS(Icons.Outlined.Newspaper, Res.string.cat_news, "news", "politics"),
    HOWTO(Icons.Outlined.Lightbulb, Res.string.cat_howto, "howto", "how", "style"),
    SPORTS(Icons.Outlined.SportsSoccer, Res.string.cat_sports, "sports", "sport"),
    FILM(Icons.Outlined.Movie, Res.string.cat_film, "film", "films", "animation", "movies"),
    VEHICLES(Icons.Outlined.DirectionsCar, Res.string.cat_vehicles, "autos", "vehicles", "cars"),
    ANIMALS(Icons.Outlined.Pets, Res.string.cat_animals, "pets", "animals"),
    TRAVEL(Icons.Outlined.Flight, Res.string.cat_travel, "travel", "travels", "events"),
    PEOPLE(Icons.Outlined.Groups, Res.string.cat_people, "people", "blogs"),
    ACTIVISM(Icons.Outlined.VolunteerActivism, Res.string.cat_activism, "nonprofits", "activism"),
    ART(Icons.Outlined.Palette, Res.string.cat_art, "art", "arts"),
    KIDS(Icons.Outlined.ChildCare, Res.string.cat_kids, "kids"),
    FOOD(Icons.Outlined.Restaurant, Res.string.cat_food, "food", "cooking"),
    ;

    companion object {
        fun of(category: String): CategoryKind? {
            val words = category.lowercase().split(Regex("[^\\p{L}]+")).toSet()
            return entries.firstOrNull { kind -> kind.words.any { it in words } }
        }
    }
}

internal fun categoryIcon(category: String): ImageVector = CategoryKind.of(category)?.icon ?: Icons.Outlined.Category

// why: feed sections are named by each extension ("Trending", "Most viewed", "Live now"); the ones that are content categories ("Music", "Gaming") reuse the category icons
private val sectionIcons = listOf(
    Icons.AutoMirrored.Outlined.TrendingUp to setOf("trending"),
    Icons.Outlined.Whatshot to setOf("popular", "hot", "top"),
    Icons.Outlined.Schedule to setOf("recent", "new", "latest"),
    Icons.Outlined.Visibility to setOf("viewed", "views"),
    Icons.Outlined.LiveTv to setOf("live"),
    Icons.Outlined.Place to setOf("local"),
)

internal fun feedSectionIcon(title: String): ImageVector {
    val words = title.lowercase().split(Regex("[^\\p{L}]+")).toSet()
    return sectionIcons.firstOrNull { (_, w) -> w.any { it in words } }?.first ?: categoryIcon(title)
}

@Composable
internal fun categoryLabelOrSourceName(category: String): String = LocalExtensionTexts.current.anySource(category) ?: CategoryKind.of(category)?.let { stringResource(it.label) } ?: category

@Composable
internal fun CategoryChip(category: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = FilterChip(
    selected,
    onClick,
    { Text(categoryLabelOrSourceName(category)) },
    modifier = modifier,
    leadingIcon = { Icon(categoryIcon(category), null, Modifier.size(18.dp)) },
)

/** Category chips (callers pass them most used first) as the row segment that collapses first. */
internal fun categorySegment(
    categories: List<String>,
    picked: Set<String>,
    title: String,
    onInspect: ((String) -> Unit)? = null,
    onToggle: (String) -> Unit,
) = ChipSegment(
    categories.map { c ->
        RowChip("cat/$c", c in picked) {
            val inspectLabel = stringResource(Res.string.groups_channels)
            val mod = if (onInspect == null) Modifier else Modifier.chipInspectable("cat/$c", inspectLabel) { onInspect(c) }
            CategoryChip(c, c in picked, mod) { onToggle(c) }
        }
    },
    collapseRank = 0,
    title = title,
    divider = true,
)
