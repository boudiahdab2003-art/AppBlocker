package com.appblocker.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.appblocker.R
import com.appblocker.data.FilterState
import com.appblocker.data.NetworkFilter
import com.appblocker.ui.theme.AppCard
import com.appblocker.ui.theme.Space
import com.appblocker.ui.theme.appBackground
import com.appblocker.ui.theme.pageWidth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Test tags for the rendering test. */
const val NETDNS_STATUS_TAG = "netdns_status"
const val NETDNS_STEPS_TAG = "netdns_steps"
const val NETDNS_COPY_TAG = "netdns_copy"
const val NETDNS_SETTINGS_TAG = "netdns_settings"
const val NETDNS_LIST_TAG = "netdns_list"

/**
 * **The screen that sets up the one protection this app cannot run itself.**
 *
 * Asked for on 26 Aug 2026, and worth it for a reason specific to this codebase: every other layer
 * needs the accessibility service alive and a readable screen, and "switched on but dead" is the
 * failure this app has spent the most releases on. A system DNS setting has none of that exposure.
 * It is not an app, so nothing can kill it.
 *
 * The price is that Android will not let an app set it (that needs `WRITE_SECURE_SETTINGS`, which
 * means a cable, which this app does not ask anyone for). So this screen does what the accessibility
 * setup already does: **hand him the exact thing to paste, open the right page, and then prove it
 * worked** rather than claim it did. The status card is read from the live network, never from a
 * flag we set when he tapped the button — the same "prove it, don't claim it" rule the repair
 * screen exists to enforce.
 *
 * @param stateOverride rendering tests drive every card without a network.
 */
@Composable
fun NetworkFilterScreen(onBack: () -> Unit, stateOverride: FilterState? = null) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    // Looked at again and again while the page is in front. Coming back from Settings recomposes
    // nothing, so one reading went on saying "off" after he had fixed it, and Android itself needs
    // a few seconds to accept a new server, so one more reading on the way back is not enough.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var live by remember { mutableStateOf(stateOverride ?: NetworkFilter.read(context).state) }
    LaunchedEffect(stateOverride) {
        if (stateOverride != null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                live = withContext(Dispatchers.IO) { NetworkFilter.read(context).state }
                delay(2_000)
            }
        }
    }
    val state = stateOverride ?: live

    Column(Modifier.fillMaxSize().background(appBackground()).safeDrawingPadding()) {
        EditorTopBar(title = stringResource(R.string.netdns_title), onBack = onBack)
        LazyColumn(
            Modifier.fillMaxHeight().pageWidth().padding(horizontal = 20.dp)
                .testTag(NETDNS_LIST_TAG),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            item { StatusCard(state) }

            if (state != FilterState.FILTERING && state != FilterState.CANT_TELL) {
                item { Card(R.string.netdns_what_title, R.string.netdns_what_body, R.string.netdns_what_body_2) }

                item {
                    AppCard(modifier = Modifier.testTag(NETDNS_STEPS_TAG)) {
                        Heading(stringResource(R.string.netdns_steps_title))
                        Spacer(Modifier.height(Space.sm))
                        Step(1, stringResource(R.string.netdns_step_1))
                        Step(2, stringResource(R.string.netdns_step_2))
                        Step(3, stringResource(R.string.netdns_step_3))
                        Step(4, stringResource(R.string.netdns_step_4))
                        Step(5, stringResource(R.string.netdns_step_5))
                        Spacer(Modifier.height(Space.md))
                        AddressBox()
                        Spacer(Modifier.height(Space.md))
                        GradientButton(
                            text = stringResource(
                                if (copied) R.string.netdns_copied else R.string.netdns_copy,
                            ),
                            onClick = {
                                copyAddress(context)
                                copied = true
                            },
                            modifier = Modifier.testTag(NETDNS_COPY_TAG),
                        )
                        Spacer(Modifier.height(Space.sm))
                        GradientButton(
                            text = stringResource(R.string.netdns_open_settings),
                            onClick = { openPrivateDnsSettings(context) },
                            modifier = Modifier.testTag(NETDNS_SETTINGS_TAG),
                        )
                    }
                }

                item { Card(R.string.netdns_why_title, R.string.netdns_why_body) }
            }
            item { Spacer(Modifier.height(Space.lg)) }
        }
    }
}

@Composable
private fun StatusCard(state: FilterState) {
    val on = state == FilterState.FILTERING
    val color = when (state) {
        FilterState.FILTERING -> MaterialTheme.colorScheme.primary
        // "Can't tell" is not a failure of his, so it must not be painted like one.
        FilterState.CANT_TELL -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.error
    }
    val (title, body) = when (state) {
        FilterState.FILTERING -> R.string.netdns_status_on to R.string.netdns_status_on_body
        FilterState.ON_BUT_UNKNOWN ->
            R.string.netdns_status_unknown to R.string.netdns_status_unknown_body
        FilterState.OFF -> R.string.netdns_status_off to R.string.netdns_status_off_body
        FilterState.CANT_TELL ->
            R.string.netdns_status_unknown_device to R.string.netdns_status_unknown_device_body
    }
    AppCard(modifier = Modifier.testTag(NETDNS_STATUS_TAG)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    stringResource(body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (on) return@AppCard
    }
}

/** The hostname, big and selectable-looking, so a mistyped character is obvious before it becomes
 *  a phone with no working DNS. */
@Composable
private fun AddressBox() {
    Text(
        stringResource(R.string.netdns_address_label),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Space.xs))
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(Space.md),
    ) {
        Text(
            NetworkFilter.RECOMMENDED,
            // Small enough for one line: a size up, the last letter stood alone on a second one.
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
    Spacer(Modifier.height(Space.sm))
    // Written after this exact filter silently blocked AppBlocker's own reporting server for six
    // days: family resolvers block dynamic-DNS domains as a category (they are a standard way to
    // evade filters), the app's own address happened to be one, and nothing anywhere said so.
    // The app now detects it — see HealthFacts' delivery facts — but the person switching the
    // filter on deserves to know the shape of the trade before it costs them anything.
    Text(
        stringResource(R.string.netdns_blocks_categories),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Card(titleRes: Int, vararg bodyRes: Int) {
    AppCard {
        Heading(stringResource(titleRes))
        for (b in bodyRes) {
            Spacer(Modifier.height(Space.sm))
            Text(
                stringResource(b),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun Step(number: Int, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = Space.xs)) {
        Text(
            "$number.",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(Space.md))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun copyAddress(context: Context) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("dns", NetworkFilter.RECOMMENDED))
    }
}

/**
 * Opens the Private DNS page, or the closest thing this phone has.
 *
 * ⚠️ **Where this setting lives is not standard.** Stock Android has a dedicated action from
 * Android 10; before that, and on several OEM skins, it is a row inside the network settings with
 * a vendor-specific route (Xiaomi files it under "Connection & sharing"). So this walks a list
 * rather than trusting one intent, exactly as the accessibility deep link does — and the steps on
 * the screen name the row, because **a button that lands on the wrong page is worse than no button**
 * (the v1.137 setup-guide lesson).
 */
private fun openPrivateDnsSettings(context: Context) {
    val candidates = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add("android.settings.PRIVATE_DNS_SETTINGS")
        add(Settings.ACTION_WIRELESS_SETTINGS)
        add(Settings.ACTION_SETTINGS)
    }
    for (action in candidates) {
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
}
