package com.appblocker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Timelapse
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appblocker.R
import com.appblocker.ui.theme.AppShapes

/**
 * **Profile's four big shortcuts** (invariant 122, his pick "Grouped and short"): the places he goes,
 * instead of three-line rows. "Your counter" is a way IN only — it never shows the count, which lives
 * on its own screen and nowhere else (his rule from the recovery screen: it does not come and find
 * him on a bad day).
 */
@Composable
internal fun ProfileShortcuts(
    onCounter: () -> Unit,
    onJournal: () -> Unit,
    onGuides: () -> Unit,
    onWhatsNew: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Shortcut(Modifier.weight(1f), Icons.Filled.Timelapse, Color(0xFF7C5CFF), stringResource(R.string.profile_counter_title), onCounter)
        Shortcut(Modifier.weight(1f), Icons.Filled.Create, Color(0xFFF08A24), stringResource(R.string.profile_journal_title), onJournal)
    }
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Shortcut(Modifier.weight(1f), Icons.AutoMirrored.Filled.MenuBook, Color(0xFF12A150), stringResource(R.string.profile_shortcut_guides), onGuides)
        Shortcut(Modifier.weight(1f), Icons.Filled.AutoAwesome, Color(0xFF2D6BFF), stringResource(R.string.profile_changelog_title), onWhatsNew)
    }
}

@Composable
private fun Shortcut(modifier: Modifier, icon: ImageVector, tint: Color, title: String, onClick: () -> Unit) {
    Card(
        modifier.clickable(onClick = onClick),
        shape = AppShapes.card,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
    ) {
        Column(Modifier.padding(16.dp)) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text(
                title, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 2,
            )
        }
    }
}
