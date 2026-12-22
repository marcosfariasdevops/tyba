package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.ui.graphics.vector.ImageVector
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title

// why: feed sections are named by each extension ("Trending", "Most viewed", "Live now"); the ones that are content categories ("Music", "Gaming") reuse the category icons
private val sectionIcons = listOf(
    Icons.AutoMirrored.Outlined.TrendingUp to setOf("trending"),
    Icons.Outlined.Whatshot to setOf("popular", "hot", "top"),
    Icons.Outlined.Schedule to setOf("recent", "new", "latest"),
    Icons.Outlined.Visibility to setOf("viewed", "views"),
    Icons.Outlined.LiveTv to setOf("live"),
    Icons.Outlined.Place to setOf("local"),
)

fun feedSectionIcon(title: String): ImageVector {
    val words = title.lowercase().split(Regex("[^\\p{L}]+")).toSet()
    return sectionIcons.firstOrNull { (_, w) -> w.any { it in words } }?.first ?: categoryIcon(title)
}
