package com.appblocker.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.appblocker.R
import com.appblocker.data.PanicLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val NOTHING = PanicLock.Now(0, 0L)

/**
 * **The one-tap "I'm struggling" lock** (invariant 132, [PanicLock]).
 *
 * Written for the hard moment: no will left to open Quick Block and wait for its list. So it is the
 * first thing on the Blocking tab, it is one tap with no confirmation, and the tap reads no app list
 * and decodes no icon. Once it has run, the card says how many apps are locked and until when; a
 * second tap only adds any social app installed since (a lock is never shortened).
 */
@Composable
internal fun PanicButton() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tick = resumeTick()
    var locked by remember { mutableIntStateOf(0) }
    var leftMs by remember { mutableLongStateOf(0L) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(tick, leftMs > 0L) {
        while (true) {
            val now = withContext(Dispatchers.IO) { runCatching { PanicLock.lockedNow(context) }.getOrDefault(NOTHING) }
            locked = now.locked
            leftMs = now.leftMs
            if (leftMs <= 0L) break
            // Once more when it ends, or the card would go on saying "locked" on an open page.
            delay(leftMs + 1_000)
        }
    }
    val active = locked > 0 && leftMs > 0L
    val until = remember(leftMs) { soonText(context, System.currentTimeMillis() + leftMs) }
    val nothingText = stringResource(R.string.panic_nothing)
    val failedText = stringResource(R.string.panic_failed)

    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(RoundedCornerShape(16.dp))
            .background(
                if (active) Brush.linearGradient(listOf(Color(0xFF3A1520), Color(0xFF2A1018)))
                else Brush.linearGradient(listOf(Color(0xFFE11D48), Color(0xFFB91C1C))),
            )
            .clickable(enabled = !busy) {
                busy = true
                scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching { PanicLock.engage(context) }.getOrNull() }
                    val now = withContext(Dispatchers.IO) {
                        runCatching { PanicLock.lockedNow(context) }.getOrDefault(NOTHING)
                    }
                    locked = now.locked
                    leftMs = now.leftMs
                    busy = false
                    val msg = when {
                        r == null || !r.stored -> failedText
                        r.count == 0 -> nothingText
                        else -> context.resources.getQuantityString(
                            R.plurals.panic_done, r.count, r.count,
                            soonText(context, System.currentTimeMillis() + r.durationMs),
                        )
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }
            }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (active) Icons.Filled.Lock else Icons.Filled.Shield,
            contentDescription = null,
            tint = if (active) Color(0xFFFF5A6E) else Color.White,
            modifier = Modifier.size(30.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (active) stringResource(R.string.panic_active_title, until)
                else stringResource(R.string.panic_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            Text(
                if (active) pluralStringResource(R.plurals.panic_active_body, locked, locked)
                else stringResource(R.string.panic_body, rememberPhoneClock().morning()),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.9f),
            )
        }
    }
}
