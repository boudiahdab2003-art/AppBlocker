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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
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
 * **"Your blocking": four tiles, each a big number and a word** (invariant 120, his pick "Status
 * first"). They replace the Blocked words and Locks cards and the unlabelled icon bar, so the whole
 * set-up reads at a glance: what is blocked, and how much of it.
 */
@Composable
internal fun BlockingTiles(
    apps: Int,
    allowlist: Boolean,
    words: Int,
    locks: Int,
    schedules: Int,
    onApps: () -> Unit,
    onWords: () -> Unit,
    onLocks: () -> Unit,
    onSchedules: () -> Unit,
) {
    Text(
        stringResource(R.string.blocking_your_blocking),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Tile(
            Modifier.weight(1f), apps,
            stringResource(if (allowlist) R.string.tile_apps_allowed else R.string.tile_apps),
            if (allowlist) Icons.Filled.CheckCircle else Icons.Filled.Block, Color(0xFF2D6BFF), onApps,
        )
        Tile(Modifier.weight(1f), words, stringResource(R.string.blocked_words), Icons.Filled.Language, Color(0xFF12A150), onWords)
    }
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Tile(Modifier.weight(1f), locks, stringResource(R.string.tile_locks), Icons.Filled.Lock, Color(0xFFF08A24), onLocks)
        Tile(Modifier.weight(1f), schedules, stringResource(R.string.tile_schedules), Icons.Filled.CalendarMonth, Color(0xFF7C5CFF), onSchedules)
    }
}

@Composable
private fun Tile(
    modifier: Modifier,
    count: Int,
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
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
                count.toString(), fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
            )
        }
    }
}
