package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow

/** A line of a book's table of contents, indented by its [depth]; [here] marks the one being read. The reader's contents and a local book's page draw it. */
@Composable
fun BookTocRow(title: String, depth: Int, here: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) = ListItem(
    headlineContent = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = if (here) FontWeight.Bold else null) },
    // why: the highlight is drawn here, before the indent, so it spans the row at every depth and only the words move in
    modifier = modifier.semantics { selected = here }.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .background(if (here) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent).padding(start = Spacing.lg * depth),
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
)
