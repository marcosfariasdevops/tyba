package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.SentimentVerySatisfied
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.TheaterComedy
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cat_activism
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cat_animals
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cat_art
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cat_comedy
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cat_education
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cat_entertainment
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cat_film
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cat_food
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cat_gaming
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cat_howto
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cat_kids
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cat_music
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cat_news
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cat_people
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cat_sports
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cat_tech
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cat_travel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cat_vehicles
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// why: sources name categories their own way (YouTube "Pets & Animals", PeerTube "Animals"), so a kind matches by word
enum class CategoryKind(val icon: ImageVector, val label: StringResource, vararg val words: String) {
    TECH(Icons.Outlined.Memory, CoreRes.string.cat_tech, "science", "technology", "tech"),
    GAMING(Icons.Outlined.SportsEsports, CoreRes.string.cat_gaming, "gaming", "games", "game"),
    MUSIC(Icons.Outlined.MusicNote, CoreRes.string.cat_music, "music"),
    EDUCATION(Icons.Outlined.School, CoreRes.string.cat_education, "education"),
    COMEDY(Icons.Outlined.SentimentVerySatisfied, CoreRes.string.cat_comedy, "comedy"),
    ENTERTAINMENT(Icons.Outlined.TheaterComedy, CoreRes.string.cat_entertainment, "entertainment"),
    NEWS(Icons.Outlined.Newspaper, CoreRes.string.cat_news, "news", "politics"),
    HOWTO(Icons.Outlined.Lightbulb, CoreRes.string.cat_howto, "howto", "how", "style"),
    SPORTS(Icons.Outlined.SportsSoccer, CoreRes.string.cat_sports, "sports", "sport"),
    FILM(Icons.Outlined.Movie, CoreRes.string.cat_film, "film", "films", "animation", "movies"),
    VEHICLES(Icons.Outlined.DirectionsCar, CoreRes.string.cat_vehicles, "autos", "vehicles", "cars"),
    ANIMALS(Icons.Outlined.Pets, CoreRes.string.cat_animals, "pets", "animals"),
    TRAVEL(Icons.Outlined.Flight, CoreRes.string.cat_travel, "travel", "travels", "events"),
    PEOPLE(Icons.Outlined.Groups, CoreRes.string.cat_people, "people", "blogs"),
    ACTIVISM(Icons.Outlined.VolunteerActivism, CoreRes.string.cat_activism, "nonprofits", "activism"),
    ART(Icons.Outlined.Palette, CoreRes.string.cat_art, "art", "arts"),
    KIDS(Icons.Outlined.ChildCare, CoreRes.string.cat_kids, "kids"),
    FOOD(Icons.Outlined.Restaurant, CoreRes.string.cat_food, "food", "cooking"),
    ;

    companion object {
        fun of(category: String): CategoryKind? {
            val words = category.lowercase().split(Regex("[^\\p{L}]+")).toSet()
            return entries.firstOrNull { kind -> kind.words.any { it in words } }
        }
    }
}

fun categoryIcon(category: String): ImageVector = CategoryKind.of(category)?.icon ?: Icons.Outlined.Category

@Composable
fun categoryLabelOrSourceName(category: String): String = LocalExtensionTexts.current.anySource(category) ?: CategoryKind.of(category)?.let { stringResource(it.label) } ?: category
