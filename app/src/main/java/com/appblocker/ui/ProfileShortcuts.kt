package com.appblocker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Timelapse
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.appblocker.R
import com.appblocker.ui.theme.AppShapes

/**
 * **Profile's shortcuts** (invariant 122): the places people go, in one row under the hero, or two by
 * two where large letters need the room. "Your counter" is a way IN only — it never shows the count,
 * which lives on its own screen and nowhere else (the recovery screen's rule: it does not come and
 * find anybody on a bad day).
 */
@Composable
internal fun ProfileShortcuts(
    onCounter: () -> Unit,
    onJournal: () -> Unit,
    onGuides: () -> Unit,
    onWhatsNew: () -> Unit,
) {
    val all = listOf<@Composable (Modifier) -> Unit>(
        { Shortcut(it, Icons.Filled.Timelapse, Tile.violet, stringResource(R.string.profile_counter_title), onCounter) },
        { Shortcut(it, Icons.Filled.Create, Tile.orange, stringResource(R.string.profile_journal_title), onJournal) },
        { Shortcut(it, Icons.AutoMirrored.Filled.MenuBook, Tile.green, stringResource(R.string.profile_shortcut_guides), onGuides) },
        { Shortcut(it, Icons.Filled.AutoAwesome, Tile.blue, stringResource(R.string.profile_changelog_title), onWhatsNew) },
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (row in all.chunked(if (LocalDensity.current.fontScale > 1.2f) 2 else 4)) {
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                for (shortcut in row) shortcut(Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun Shortcut(modifier: Modifier, icon: ImageVector, tint: Color, title: String, onClick: () -> Unit) {
    Column(
        modifier.clip(AppShapes.card).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), AppShapes.card)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        IconTile(icon, tint, size = 44.dp)
        Text(
            title, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface, maxLines = 2,
        )
    }
}
