package com.appblocker.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.appblocker.R
import com.appblocker.data.PhoneClock
import com.appblocker.data.SavedPlace
import com.appblocker.data.Schedule
import com.appblocker.data.ScheduleType
import com.appblocker.data.StrictEdits
import com.appblocker.service.timeScheduleCanFire
import com.appblocker.ui.theme.AppCard
import com.appblocker.ui.theme.AppGradients
import com.appblocker.ui.theme.Radius
import com.appblocker.ui.theme.Space
import com.appblocker.ui.theme.appStatusColors
import com.appblocker.ui.theme.pageWidth
import com.appblocker.ui.theme.softGlow
import java.util.Calendar
import java.util.Locale

const val SCHED_LIST_TAG = "sched_list"
const val SCHED_HERO_TAG = "sched_hero"
const val SCHED_SAVE_BTN_TAG = "sched_save_btn"
const val SCHED_DAY_CHIP_TAG = "sched_day_chip"
const val SCHED_STEPPER_TAG = "sched_stepper"

private const val MASK_EVERY_DAY = 0b1111111
private const val MASK_WEEKDAYS = 0b0111110 // Mon..Fri (bit0 = Sun)
private const val MASK_WEEKENDS = 0b1000001 // Sun + Sat

@Composable
fun ScheduleEditorScreen(
    type: ScheduleType,
    existing: Schedule?,
    strictActive: Boolean,
    onBack: () -> Unit,
    vm: ScheduleViewModel = viewModel(),
    appsVm: AppListViewModel = viewModel(),
) {
    val apps by appsVm.apps.collectAsState()
    val places by vm.savedPlaces.collectAsState()
    val context = LocalContext.current
    val permTick = resumeTick()
    val hasUsage = remember(permTick) { hasUsageAccess(context) }
    val hasFine = remember(permTick) { hasLocation(context) }
    val hasBg = remember(permTick) { hasBackgroundLocation(context) }
    val locLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* re-read on resume */ }

    ScheduleEditorContent(
        type = type,
        existing = existing,
        strictActive = strictActive,
        installedApps = remember(apps) { apps.filter { it.installed } },
        savedPlaces = places,
        hasUsageAccess = hasUsage,
        hasFineLocation = hasFine,
        hasBackgroundLocation = hasBg,
        onBack = onBack,
        onDelete = { existing?.let { vm.delete(it) }; onBack() },
        onToggleEnabledImmediate = { on -> existing?.let { vm.setEnabled(it, on) } },
        onSave = { schedule -> vm.save(schedule); onBack() },
        onOpenUsageAccess = { openUsageAccess(context) },
        onRequestLocationPermission = { locLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION) },
        onOpenAppDetails = { openAppDetails(context) },
        onCaptureLocation = { onResult -> requestCurrentLocation(context, onResult) },
        onSavePlace = { placeName, la, ln -> vm.savePlace(placeName, la, ln) },
        onDeletePlace = { vm.deletePlace(it) },
    )
}

/**
 * Stateless-friendly Schedule Editor body ("Calm Blueprint Cards") so rendering tests can measure
 * Time and Usage Limit layouts at large system fonts and tablet widths without Room/ViewModels.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleEditorContent(
    type: ScheduleType,
    existing: Schedule?,
    strictActive: Boolean,
    installedApps: List<AppItem>,
    savedPlaces: List<SavedPlace>,
    hasUsageAccess: Boolean,
    hasFineLocation: Boolean,
    hasBackgroundLocation: Boolean,
    onBack: () -> Unit,
    onDelete: () -> Unit,
    onToggleEnabledImmediate: (Boolean) -> Unit,
    onSave: (Schedule) -> Unit,
    onOpenUsageAccess: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onOpenAppDetails: () -> Unit,
    onCaptureLocation: ((Double, Double) -> Unit) -> Unit,
    onSavePlace: (String, Double, Double) -> Unit,
    onDeletePlace: (SavedPlace) -> Unit,
) {
    val defaultScheduleName = stringResource(defaultNameRes(type))
    var name by remember { mutableStateOf(existing?.name ?: defaultScheduleName) }
    var start by remember { mutableIntStateOf(existing?.startMinutes ?: 9 * 60) }
    var end by remember { mutableIntStateOf(existing?.endMinutes ?: 17 * 60) }
    var daysMask by remember { mutableIntStateOf(existing?.daysMask ?: MASK_EVERY_DAY) }
    var limit by remember { mutableIntStateOf(existing?.limitMinutes ?: 30) }
    var limitCount by remember { mutableIntStateOf(existing?.limitCount ?: 5) }
    var anyWifi by remember { mutableStateOf(existing?.wifiSsid.isNullOrBlank()) }
    var wifiSsid by remember { mutableStateOf(existing?.wifiSsid ?: "") }
    var lat by remember { mutableStateOf(existing?.latitude ?: 0.0) }
    var lng by remember { mutableStateOf(existing?.longitude ?: 0.0) }
    var radius by remember { mutableIntStateOf(existing?.radiusMeters ?: 150) }
    var locCaptured by remember { mutableStateOf((existing?.latitude ?: 0.0) != 0.0) }
    val selected = remember { (existing?.packages ?: emptyList()).toMutableStateList() }
    var enabled by remember { mutableStateOf(existing?.enabled ?: true) }
    var appsOpen by rememberSaveable { mutableStateOf(true) }
    var appQuery by remember { mutableStateOf("") }
    var expandedCats by rememberSaveable { mutableStateOf(listOf<String>()) }

    // A NEW schedule can always be created (adding protection is allowed during Strict Mode);
    // an EXISTING one stays locked while Strict is active so it can't be weakened.
    // A Usage limit is outside Strict (invariant 97): editable and deletable mid-session.
    val mayWeaken = existing == null || StrictEdits.mayWeaken(type, strictActive)
    val editable = mayWeaken
    // Turning an existing schedule ON strengthens blocking, which Strict permits.
    val canChangeEnabled = mayWeaken || !enabled
    val saveEnabled = editable && selected.isNotEmpty() &&
        (type != ScheduleType.LOCATION || locCaptured) &&
        (type != ScheduleType.USAGE_LIMIT || limit >= 1) &&
        (type != ScheduleType.TIME || timeScheduleCanFire(daysMask, start, end))

    val status = appStatusColors()
    val selectedApps = remember(installedApps, selected.size) {
        val chosen = selected.toSet()
        installedApps.filter { it.packageName in chosen }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            EditorTopBar(stringResource(typeTitleRes(type)), onBack) {
                if (existing != null && editable) {
                    Box(
                        Modifier
                            .padding(end = Space.md)
                            .size(40.dp)
                            .clip(RoundedCornerShape(Radius.small))
                            .background(status.warmContainer)
                            .border(1.dp, status.warmBorder, RoundedCornerShape(Radius.small))
                            .clickable(onClick = onDelete),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.sched_delete),
                            tint = status.warm,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        },
        bottomBar = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .pageWidth()
                    .padding(horizontal = Space.lg)
                    .padding(top = Space.sm, bottom = Space.xl),
            ) {
                if (editable && selected.isEmpty()) {
                    Text(
                        stringResource(R.string.sched_pick_an_app),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = Space.sm),
                    )
                }
                GradientButton(
                    text = stringResource(
                        if (existing == null) R.string.sched_create else R.string.common_save,
                    ),
                    onClick = {
                        onSave(
                            (existing ?: Schedule(name = name, type = type)).copy(
                                name = name.ifBlank { defaultScheduleName },
                                type = type,
                                startMinutes = start,
                                endMinutes = end,
                                daysMask = daysMask,
                                limitMinutes = limit,
                                limitCount = limitCount,
                                wifiSsid = if (anyWifi) "" else wifiSsid.trim(),
                                latitude = lat,
                                longitude = lng,
                                radiusMeters = radius,
                                packages = selected.toList(),
                                enabled = enabled,
                            ),
                        )
                    },
                    enabled = saveEnabled,
                    modifier = Modifier.testTag(SCHED_SAVE_BTN_TAG),
                )
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .pageWidth()
                .testTag(SCHED_LIST_TAG),
            contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            // 1. Live Blueprint Summary Hero Card
            item {
                ScheduleSummaryHero(
                    title = name.ifBlank { defaultScheduleName },
                    isNew = existing == null,
                    enabled = enabled,
                    canChange = canChangeEnabled,
                    chips = buildSummaryChips(
                        type = type,
                        start = start,
                        end = end,
                        daysMask = daysMask,
                        limit = limit,
                        limitCount = limitCount,
                        anyWifi = anyWifi,
                        wifiSsid = wifiSsid,
                        radius = radius,
                        appCount = selected.size,
                    ),
                    onEnabledChange = { on ->
                        enabled = on
                        if (existing != null) onToggleEnabledImmediate(on)
                    },
                )
            }

            // 2. Schedule Name Card
            item {
                AppCard(elevation = 3.dp) {
                    CardSectionTitle(stringResource(R.string.sched_name))
                    Spacer(Modifier.height(Space.sm))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        enabled = editable,
                        // The colour is given here, so the field cannot grey itself out when locked.
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (editable) 1f else 0.48f),
                        ),
                        shape = RoundedCornerShape(Radius.medium),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // 3. Rule Settings Card (per ScheduleType)
            when (type) {
                ScheduleType.TIME -> item {
                    TimeRuleCard(
                        start = start,
                        end = end,
                        daysMask = daysMask,
                        editable = editable,
                        onStart = { start = it },
                        onEnd = { end = it },
                        onDaysMask = { daysMask = it },
                    )
                }

                ScheduleType.USAGE_LIMIT -> item {
                    UsageLimitRuleCard(
                        limit = limit,
                        editable = editable,
                        hasUsageAccess = hasUsageAccess,
                        onLimit = { limit = it },
                        onOpenUsageAccess = onOpenUsageAccess,
                    )
                }

                ScheduleType.LAUNCH_COUNT -> item {
                    LaunchCountRuleCard(
                        limitCount = limitCount,
                        editable = editable,
                        onLimitCount = { limitCount = it },
                    )
                }

                ScheduleType.WIFI -> item {
                    WifiRuleCard(
                        anyWifi = anyWifi,
                        wifiSsid = wifiSsid,
                        editable = editable,
                        hasFineLocation = hasFineLocation,
                        onAnyWifi = { anyWifi = it },
                        onWifiSsid = { wifiSsid = it },
                        onGrantLocation = onRequestLocationPermission,
                    )
                }

                ScheduleType.LOCATION -> item {
                    LocationRuleCard(
                        editable = editable,
                        hasFineLocation = hasFineLocation,
                        hasBackgroundLocation = hasBackgroundLocation,
                        locCaptured = locCaptured,
                        lat = lat,
                        lng = lng,
                        radius = radius,
                        savedPlaces = savedPlaces,
                        onGrantLocation = onRequestLocationPermission,
                        onOpenAppDetails = onOpenAppDetails,
                        onCaptureLocation = {
                            onCaptureLocation { la, ln -> lat = la; lng = ln; locCaptured = true }
                        },
                        onPickPlace = { la, ln -> lat = la; lng = ln; locCaptured = true },
                        onRadius = { radius = it },
                        onSavePlace = { placeName -> onSavePlace(placeName, lat, lng) },
                        onDeletePlace = onDeletePlace,
                    )
                }
            }

            // 4. Apps to Block Header + Search Card
            item {
                AppsHeaderCard(
                    selectedApps = selectedApps,
                    selectedCount = selected.size,
                    expanded = appsOpen,
                    query = appQuery,
                    editable = editable,
                    onToggleExpand = { appsOpen = !appsOpen },
                    onQueryChange = { appQuery = it },
                )
            }

            if (appsOpen) {
                categorizedAppItems(
                    apps = installedApps,
                    selected = selected,
                    expandedCats = expandedCats.toSet(),
                    query = appQuery,
                    rowEnabled = { editable },
                    onToggleExpand = { cat ->
                        expandedCats = if (cat.name in expandedCats) expandedCats - cat.name
                        else expandedCats + cat.name
                    },
                    onToggle = { app, on ->
                        if (on) selected.add(app.packageName) else selected.remove(app.packageName)
                    },
                    onSelectAll = { catApps ->
                        if (editable) catApps.forEach {
                            if (!selected.contains(it.packageName)) selected.add(it.packageName)
                        }
                    },
                    onClearAll = { catApps ->
                        if (editable) catApps.forEach { selected.remove(it.packageName) }
                    },
                )
            }

            item { Spacer(Modifier.height(Space.sm)) }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────── Hero Card

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleSummaryHero(
    title: String,
    isNew: Boolean,
    enabled: Boolean,
    canChange: Boolean,
    chips: List<String>,
    onEnabledChange: (Boolean) -> Unit,
) {
    val shape = RoundedCornerShape(Radius.hero)
    val gradient = if (enabled) AppGradients.counter else AppGradients.counterFresh
    val glowColor = if (enabled) AppGradients.CounterMid else AppGradients.CounterFreshMid
    val subtitle = when {
        !canChange -> stringResource(R.string.sched_strict_note)
        isNew && enabled -> stringResource(R.string.sched_will_start)
        isNew -> stringResource(R.string.sched_saved_off)
        enabled -> stringResource(R.string.sched_enforcing)
        else -> stringResource(R.string.sched_kept)
    }

    Box(
        Modifier
            .fillMaxWidth()
            .testTag(SCHED_HERO_TAG)
            .softGlow(shape, glow = glowColor, elevation = 12.dp)
            .clip(shape)
            .background(gradient),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val radius = size.minDimension * 0.85f
            val center = Offset(size.width * 0.88f, size.height * 0.14f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x5293C5FD), Color.Transparent),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }

        Column(Modifier.fillMaxWidth().padding(horizontal = Space.xl, vertical = 18.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.92f),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = enabled,
                    enabled = canChange,
                    onCheckedChange = onEnabledChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color.White.copy(alpha = 0.34f),
                        checkedBorderColor = Color.White.copy(alpha = 0.72f),
                        uncheckedThumbColor = Color.White.copy(alpha = 0.9f),
                        uncheckedTrackColor = Color.Black.copy(alpha = 0.25f),
                        uncheckedBorderColor = Color.White.copy(alpha = 0.45f),
                        disabledCheckedThumbColor = Color.White.copy(alpha = 0.75f),
                        disabledCheckedTrackColor = Color.White.copy(alpha = 0.22f),
                    ),
                )
            }

            if (chips.isNotEmpty()) {
                Spacer(Modifier.height(Space.md))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                    verticalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    chips.forEach { chip ->
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.18f))
                                .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                chip,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun buildSummaryChips(
    type: ScheduleType,
    start: Int,
    end: Int,
    daysMask: Int,
    limit: Int,
    limitCount: Int,
    anyWifi: Boolean,
    wifiSsid: String,
    radius: Int,
    appCount: Int,
): List<String> {
    val chips = mutableListOf<String>()
    when (type) {
        ScheduleType.TIME -> {
            chips += rememberPhoneClock().window(start, end)
            chips += daysSummaryText(daysMask)
        }
        ScheduleType.USAGE_LIMIT -> {
            val h = limit / 60
            val m = limit % 60
            chips += when {
                h == 0 -> stringResource(R.string.sched_limit_per_day_min, m)
                m == 0 -> stringResource(R.string.sched_limit_per_day_h, h)
                else -> stringResource(R.string.sched_limit_per_day_hm, h, m)
            }
        }
        ScheduleType.LAUNCH_COUNT -> {
            chips += pluralStringResource(R.plurals.sched_opens_per_day, limitCount, limitCount)
        }
        ScheduleType.WIFI -> {
            chips += if (anyWifi || wifiSsid.isBlank()) {
                stringResource(R.string.sched_any_wifi)
            } else {
                stringResource(R.string.sched_wifi_named, wifiSsid.trim())
            }
        }
        ScheduleType.LOCATION -> {
            chips += stringResource(R.string.sched_within_meters, radius)
        }
    }
    chips += if (appCount == 0) {
        stringResource(R.string.sched_pick_apps_chip)
    } else {
        pluralStringResource(R.plurals.sched_apps_count, appCount, appCount)
    }
    return chips
}

@Composable
private fun daysSummaryText(mask: Int): String {
    val clean = mask and MASK_EVERY_DAY
    return when (clean) {
        MASK_EVERY_DAY -> stringResource(R.string.sched_every_day)
        MASK_WEEKDAYS -> stringResource(R.string.sched_weekdays)
        MASK_WEEKENDS -> stringResource(R.string.sched_weekends)
        0 -> stringResource(R.string.sched_no_days)
        else -> {
            val count = Integer.bitCount(clean)
            pluralStringResource(R.plurals.sched_days_count, count, count)
        }
    }
}

// ─────────────────────────────────────────────────────────────────────── Rule Cards

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimeRuleCard(
    start: Int,
    end: Int,
    daysMask: Int,
    editable: Boolean,
    onStart: (Int) -> Unit,
    onEnd: (Int) -> Unit,
    onDaysMask: (Int) -> Unit,
) {
    val largeFont = LocalDensity.current.fontScale >= 1.35f
    val clock = rememberPhoneClock()
    val shortDays = remember(clock.locale) { localeShortWeekdays(clock.locale) }
    val narrowDays = remember(clock.locale) { localeNarrowWeekdays(clock.locale) }

    AppCard(elevation = 3.dp) {
        CardSectionTitle(stringResource(R.string.sched_hours_days))
        Spacer(Modifier.height(Space.md))

        if (largeFont) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                TimeField(stringResource(R.string.sched_start), start, clock, editable, Modifier.fillMaxWidth(), onStart)
                TimeField(stringResource(R.string.sched_end), end, clock, editable, Modifier.fillMaxWidth(), onEnd)
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                TimeField(stringResource(R.string.sched_start), start, clock, editable, Modifier.weight(1f), onStart)
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                TimeField(stringResource(R.string.sched_end), end, clock, editable, Modifier.weight(1f), onEnd)
            }
        }

        Spacer(Modifier.height(Space.lg))
        CardSectionTitle(stringResource(R.string.sched_days))
        Spacer(Modifier.height(Space.sm))

        if (largeFont) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                shortDays.forEachIndexed { i, shortName ->
                    val on = (daysMask shr i) and 1 == 1
                    DayPill(
                        label = shortName,
                        selected = on,
                        enabled = editable,
                        onClick = { onDaysMask(daysMask xor (1 shl i)) },
                    )
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                narrowDays.forEachIndexed { i, narrowName ->
                    val on = (daysMask shr i) and 1 == 1
                    DayCircle(
                        label = narrowName,
                        selected = on,
                        enabled = editable,
                        modifier = Modifier.weight(1f),
                        onClick = { onDaysMask(daysMask xor (1 shl i)) },
                    )
                }
            }
        }

        Spacer(Modifier.height(Space.md))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            PresetPill(
                label = stringResource(R.string.sched_every_day),
                selected = (daysMask and MASK_EVERY_DAY) == MASK_EVERY_DAY,
                enabled = editable,
                onClick = { onDaysMask(MASK_EVERY_DAY) },
            )
            PresetPill(
                label = stringResource(R.string.sched_weekdays),
                selected = (daysMask and MASK_EVERY_DAY) == MASK_WEEKDAYS,
                enabled = editable,
                onClick = { onDaysMask(MASK_WEEKDAYS) },
            )
            PresetPill(
                label = stringResource(R.string.sched_weekends),
                selected = (daysMask and MASK_EVERY_DAY) == MASK_WEEKENDS,
                enabled = editable,
                onClick = { onDaysMask(MASK_WEEKENDS) },
            )
        }

        if (!timeScheduleCanFire(daysMask, start, end)) {
            Spacer(Modifier.height(Space.md))
            CalmNoticeCard(
                title = null,
                body = if ((daysMask and MASK_EVERY_DAY) == 0) {
                    stringResource(R.string.sched_pick_a_day)
                } else {
                    stringResource(R.string.sched_same_time, clock.ofMinute(0), clock.ofMinute(LAST_MINUTE))
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UsageLimitRuleCard(
    limit: Int,
    editable: Boolean,
    hasUsageAccess: Boolean,
    onLimit: (Int) -> Unit,
    onOpenUsageAccess: () -> Unit,
) {
    val hours = limit / 60
    val mins = limit % 60
    val presets = listOf(15, 30, 60, 120)

    AppCard(elevation = 3.dp) {
        CardSectionTitle(stringResource(R.string.sched_daily_limit))
        Spacer(Modifier.height(Space.sm))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            presets.forEach { preset ->
                val lbl = when (preset) {
                    60 -> stringResource(R.string.sched_preset_hour)
                    120 -> stringResource(R.string.sched_preset_hours, 2)
                    else -> stringResource(R.string.sched_preset_min, preset)
                }
                PresetPill(
                    label = lbl,
                    selected = limit == preset,
                    enabled = editable,
                    onClick = { onLimit(preset) },
                )
            }
        }

        Spacer(Modifier.height(Space.md))
        StepperField(
            unit = pluralStringResource(R.plurals.sched_hours_unit, hours),
            value = hours,
            min = 0,
            max = 23,
            step = 1,
            enabled = editable,
            modifier = Modifier.fillMaxWidth(),
            onChange = { onLimit(it * 60 + mins) },
        )
        Spacer(Modifier.height(Space.sm))
        StepperField(
            unit = pluralStringResource(R.plurals.sched_minutes_unit, mins),
            value = mins,
            min = 0,
            max = 59,
            step = 5,
            enabled = editable,
            modifier = Modifier.fillMaxWidth(),
            onChange = { onLimit(hours * 60 + it) },
        )

        if (!hasUsageAccess) {
            Spacer(Modifier.height(Space.md))
            CalmNoticeCard(
                title = stringResource(R.string.sched_wont_work),
                body = stringResource(R.string.sched_usage_warning_body),
                onClick = onOpenUsageAccess,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LaunchCountRuleCard(
    limitCount: Int,
    editable: Boolean,
    onLimitCount: (Int) -> Unit,
) {
    val presets = listOf(3, 5, 10, 20)
    AppCard(elevation = 3.dp) {
        CardSectionTitle(stringResource(R.string.sched_open_limit))
        Spacer(Modifier.height(Space.sm))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            presets.forEach { p ->
                PresetPill(
                    label = p.toString(),
                    selected = limitCount == p,
                    enabled = editable,
                    onClick = { onLimitCount(p) },
                )
            }
        }

        Spacer(Modifier.height(Space.md))
        StepperField(
            unit = pluralStringResource(R.plurals.sched_opens_unit, limitCount),
            value = limitCount,
            min = 1,
            max = 999,
            step = 1,
            enabled = editable,
            modifier = Modifier.fillMaxWidth(),
            onChange = onLimitCount,
        )
    }
}

@Composable
private fun WifiRuleCard(
    anyWifi: Boolean,
    wifiSsid: String,
    editable: Boolean,
    hasFineLocation: Boolean,
    onAnyWifi: (Boolean) -> Unit,
    onWifiSsid: (String) -> Unit,
    onGrantLocation: () -> Unit,
) {
    AppCard(elevation = 3.dp) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.sched_any_wifi),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Switch(checked = anyWifi, enabled = editable, onCheckedChange = onAnyWifi)
        }

        if (!anyWifi) {
            Spacer(Modifier.height(Space.sm))
            OutlinedTextField(
                value = wifiSsid,
                onValueChange = onWifiSsid,
                label = {
                    Text(
                        stringResource(R.string.sched_wifi_name),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                singleLine = true,
                enabled = editable,
                textStyle = MaterialTheme.typography.bodyLarge,
                shape = RoundedCornerShape(Radius.medium),
                modifier = Modifier.fillMaxWidth(),
            )
            if (hasFineLocation) {
                Spacer(Modifier.height(Space.sm))
                Text(
                    stringResource(R.string.sched_wifi_needs_location),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Spacer(Modifier.height(Space.md))
                CalmNoticeCard(
                    title = stringResource(R.string.sched_wont_work),
                    body = stringResource(R.string.sched_wifi_needs_location_body),
                )
                Spacer(Modifier.height(Space.sm))
                GradientButton(
                    text = stringResource(R.string.sched_grant_location),
                    enabled = editable,
                    onClick = onGrantLocation,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocationRuleCard(
    editable: Boolean,
    hasFineLocation: Boolean,
    hasBackgroundLocation: Boolean,
    locCaptured: Boolean,
    lat: Double,
    lng: Double,
    radius: Int,
    savedPlaces: List<SavedPlace>,
    onGrantLocation: () -> Unit,
    onOpenAppDetails: () -> Unit,
    onCaptureLocation: () -> Unit,
    onPickPlace: (Double, Double) -> Unit,
    onRadius: (Int) -> Unit,
    onSavePlace: (String) -> Unit,
    onDeletePlace: (SavedPlace) -> Unit,
) {
    var showSaveDialog by remember { mutableStateOf(false) }
    var placeToDelete by remember { mutableStateOf<SavedPlace?>(null) }

    AppCard(elevation = 3.dp) {
        CardSectionTitle(stringResource(R.string.sched_location))
        Spacer(Modifier.height(Space.sm))

        if (!hasFineLocation) {
            Text(
                stringResource(R.string.sched_location_needed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Space.md))
            GradientButton(
                text = stringResource(R.string.sched_grant_location),
                enabled = editable,
                onClick = onGrantLocation,
            )
        } else {
            Text(
                if (locCaptured) {
                    stringResource(
                        R.string.sched_captured,
                        "%.4f".format(Locale.ROOT, lat),
                        "%.4f".format(Locale.ROOT, lng),
                    )
                } else {
                    stringResource(R.string.sched_no_location)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Space.sm))
            GradientButton(
                text = stringResource(R.string.sched_use_location),
                enabled = editable,
                onClick = onCaptureLocation,
            )
            if (locCaptured && editable) {
                Spacer(Modifier.height(Space.xs))
                TextButton(
                    onClick = { showSaveDialog = true },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(
                        stringResource(R.string.sched_save_place),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            if (savedPlaces.isNotEmpty()) {
                Spacer(Modifier.height(Space.md))
                CardSectionTitle(stringResource(R.string.sched_saved_places))
                Spacer(Modifier.height(Space.sm))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                    verticalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    savedPlaces.forEach { place ->
                        val isSel = locCaptured && place.latitude == lat && place.longitude == lng
                        PlaceChip(
                            label = place.name,
                            selected = isSel,
                            enabled = editable,
                            onClick = { onPickPlace(place.latitude, place.longitude) },
                            onLongClick = { if (editable) placeToDelete = place },
                        )
                    }
                }
                Spacer(Modifier.height(Space.xs))
                Text(
                    stringResource(R.string.sched_longpress_tip),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!hasBackgroundLocation) {
                Spacer(Modifier.height(Space.md))
                CalmNoticeCard(
                    title = stringResource(R.string.sched_needs_all_the_time),
                    body = stringResource(R.string.sched_bg_location_body),
                    onClick = onOpenAppDetails,
                )
            }

            Spacer(Modifier.height(Space.md))
            CardSectionTitle(stringResource(R.string.sched_radius))
            Spacer(Modifier.height(Space.sm))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                listOf(100, 250, 500).forEach { r ->
                    PresetPill(
                        label = stringResource(R.string.sched_meters, r),
                        selected = radius == r,
                        enabled = editable,
                        onClick = { onRadius(r) },
                    )
                }
            }
        }
    }

    if (showSaveDialog) {
        TextInputDialog(
            title = stringResource(R.string.sched_name_place),
            label = stringResource(R.string.sched_place_label),
            onConfirm = { onSavePlace(it); showSaveDialog = false },
            onDismiss = { showSaveDialog = false },
        )
    }
    placeToDelete?.let { p ->
        DeletePlaceDialog(
            placeName = p.name,
            onConfirm = { onDeletePlace(p); placeToDelete = null },
            onDismiss = { placeToDelete = null },
        )
    }
}

// ─────────────────────────────────────────────────────────────────────── Apps Card

@Composable
private fun AppsHeaderCard(
    selectedApps: List<AppItem>,
    selectedCount: Int,
    expanded: Boolean,
    query: String,
    editable: Boolean,
    onToggleExpand: () -> Unit,
    onQueryChange: (String) -> Unit,
) {
    AppCard(elevation = 3.dp) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.small))
                .clickable(onClick = onToggleExpand)
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.sched_apps_to_block),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(Space.sm))
            Row(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    pluralStringResource(R.plurals.sched_apps_count, selectedCount, selectedCount),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        if (selectedApps.isNotEmpty()) {
            Spacer(Modifier.height(Space.sm))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                selectedApps.take(5).forEach { app -> MiniAppIcon(app) }
                if (selectedApps.size > 5) {
                    Text(
                        "+" + (selectedApps.size - 5),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 2.dp),
                    )
                }
            }
        }

        if (expanded) {
            Spacer(Modifier.height(Space.md))
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                leadingIcon = {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                placeholder = {
                    Text(
                        stringResource(R.string.editor_search_apps),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                singleLine = true,
                enabled = editable,
                textStyle = MaterialTheme.typography.bodyLarge,
                shape = RoundedCornerShape(Radius.large),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun MiniAppIcon(item: AppItem) {
    val shape = RoundedCornerShape(10.dp)
    when {
        item.icon != null -> Image(
            item.icon.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier.size(34.dp).clip(shape),
        )
        item.accentColor != null -> {
            val brand = Color(item.accentColor)
            val onBrand = if (brand.luminance() > 0.5f) Color.Black else Color.White
            Box(
                Modifier.size(34.dp).clip(shape).background(brand),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    item.label.take(1).uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    color = onBrand,
                )
            }
        }
        else -> Box(
            Modifier.size(34.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Apps,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────── Building Blocks

@Composable
private fun CardSectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeField(
    label: String,
    minutes: Int,
    clock: PhoneClock,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onPick: (Int) -> Unit,
) {
    var show by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(Radius.medium)
    Column(
        modifier
            .alpha(if (enabled) 1f else 0.48f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f), shape)
            .clickable(enabled = enabled) { show = true }
            .padding(vertical = 12.dp, horizontal = Space.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            clock.ofMinute(minutes),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
    if (show) {
        val state = rememberTimePickerState(minutes / 60, minutes % 60, clock.h24)
        AlertDialog(
            onDismissRequest = { show = false },
            confirmButton = {
                TextButton(onClick = { onPick(state.hour * 60 + state.minute); show = false }) {
                    Text(
                        stringResource(R.string.common_ok),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { show = false }) {
                    Text(
                        stringResource(R.string.common_cancel),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            },
            text = { TimePicker(state = state) },
        )
    }
}

@Composable
private fun DayCircle(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier
            .testTag(SCHED_DAY_CHIP_TAG)
            .alpha(if (enabled) 1f else 0.48f)
            .heightIn(min = 44.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun DayPill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        Modifier
            .testTag(SCHED_DAY_CHIP_TAG)
            .alpha(if (enabled) 1f else 0.48f)
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(Radius.small))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun PresetPill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(999.dp)
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
    val borderColor = if (selected) Color.Transparent else MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
    Box(
        Modifier
            .alpha(if (enabled) 1f else 0.48f)
            .heightIn(min = 40.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = fg,
            maxLines = 1,
        )
    }
}

/**
 * Full-width roomy stepper with − / + buttons and direct numeric input, always kept inside
 * [min]..[max]. Never squeezed side-by-side so it works cleanly at 1.5× large system font.
 */
@Composable
private fun StepperField(
    unit: String,
    value: Int,
    min: Int,
    max: Int,
    step: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onChange: (Int) -> Unit,
) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    val shape = RoundedCornerShape(Radius.medium)
    Row(
        modifier
            .testTag(SCHED_STEPPER_TAG)
            .alpha(if (enabled) 1f else 0.52f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        StepperIconBtn(
            icon = Icons.Filled.Remove,
            contentDescription = stringResource(R.string.sched_decrease, unit),
            enabled = enabled && value > min,
            onClick = { onChange((value - step).coerceIn(min, max)) },
        )

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.weight(1f).padding(horizontal = Space.sm),
        ) {
            BasicTextField(
                value = text,
                onValueChange = { new ->
                    val digits = new.filter { it.isDigit() }.take(4)
                    text = digits
                    digits.toIntOrNull()?.coerceIn(min, max)?.let(onChange)
                },
                enabled = enabled,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.End,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.width(68.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                unit,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 3.dp),
            )
        }

        StepperIconBtn(
            icon = Icons.Filled.Add,
            contentDescription = stringResource(R.string.sched_increase, unit),
            enabled = enabled && value < max,
            onClick = { onChange((value + step).coerceIn(min, max)) },
        )
    }
}

@Composable
private fun StepperIconBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(Radius.small)
    val bg = if (enabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    Box(
        Modifier
            .size(46.dp)
            .clip(shape)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = fg, modifier = Modifier.size(22.dp))
    }
}

/** Calm warm amber notice card for missing permissions or invalid time ranges (never harsh red). */
@Composable
private fun CalmNoticeCard(
    title: String?,
    body: String,
    onClick: (() -> Unit)? = null,
) {
    val status = appStatusColors()
    val shape = RoundedCornerShape(Radius.medium)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(status.warmContainer)
            .border(1.dp, status.warmBorder, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            Icons.Filled.WarningAmber,
            contentDescription = null,
            tint = status.warm,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            if (title != null) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = status.warm,
                )
                Spacer(Modifier.height(4.dp))
            }
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun TextInputDialog(
    title: String,
    label: String,
    initial: String = "",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    val valid = text.trim().isNotEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onConfirm(text.trim()) }) {
                Text(stringResource(R.string.common_save), style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), style = MaterialTheme.typography.labelLarge)
            }
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(30) },
                label = { Text(label, style = MaterialTheme.typography.bodyMedium) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge,
            )
        },
    )
}

@Composable
private fun DeletePlaceDialog(
    placeName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val status = appStatusColors()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = Space.xl, vertical = Space.xl)
                .pageWidth(),
            shape = RoundedCornerShape(Radius.large),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(Space.xl),
            ) {
                Text(
                    stringResource(R.string.sched_delete_place),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(Space.sm))
                Text(
                    stringResource(R.string.sched_delete_place_body, placeName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Space.lg))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(status.warmContainer)
                        .border(1.dp, status.warmBorder, RoundedCornerShape(999.dp))
                        .clickable(onClick = onConfirm)
                        .padding(horizontal = Space.lg, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.common_delete),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = status.warm,
                    )
                }
                Spacer(Modifier.height(Space.xs))
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(
                        stringResource(R.string.common_cancel),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaceChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        Modifier
            .alpha(if (enabled) 1f else 0.48f)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Text(label, maxLines = 1, color = fg, style = MaterialTheme.typography.labelLarge)
    }
}

// ─────────────────────────────────────────────────────────────────────── Helpers

/** The latest a schedule can end: 23:59. */
private const val LAST_MINUTE = 24 * 60 - 1

private fun defaultNameRes(type: ScheduleType): Int = when (type) {
    ScheduleType.TIME -> R.string.sched_default_time
    ScheduleType.USAGE_LIMIT -> R.string.sched_default_usage
    ScheduleType.LAUNCH_COUNT -> R.string.sched_default_launch
    ScheduleType.WIFI -> R.string.sched_default_wifi
    ScheduleType.LOCATION -> R.string.sched_default_location
}

private fun typeTitleRes(type: ScheduleType): Int = when (type) {
    ScheduleType.TIME -> R.string.sched_title_time
    ScheduleType.USAGE_LIMIT -> R.string.sched_title_usage
    ScheduleType.LAUNCH_COUNT -> R.string.sched_title_launch
    ScheduleType.WIFI -> R.string.sched_title_wifi
    ScheduleType.LOCATION -> R.string.sched_title_location
}

/** Seven localized short weekday labels starting at Sunday (matching `daysMask` bit0 = Sunday). */
internal fun localeShortWeekdays(locale: Locale): List<String> {
    val cal = Calendar.getInstance(locale)
    return (Calendar.SUNDAY..Calendar.SATURDAY).map { dayOfWeek ->
        cal.set(Calendar.DAY_OF_WEEK, dayOfWeek)
        cal.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, locale).orEmpty()
    }
}

/**
 * Seven localized narrow (single-letter) weekday labels starting at Sunday (bit0 = Sunday).
 * Uses [Calendar.NARROW_STANDALONE] so languages like Arabic render seven distinct letters
 * (ح ن ث ر خ ج س) instead of seven identical leading letters from the short names.
 */
internal fun localeNarrowWeekdays(locale: Locale): List<String> {
    val cal = Calendar.getInstance(locale)
    return (Calendar.SUNDAY..Calendar.SATURDAY).map { dayOfWeek ->
        cal.set(Calendar.DAY_OF_WEEK, dayOfWeek)
        cal.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.NARROW_STANDALONE, locale)
            ?.takeIf { it.isNotBlank() }
            ?: cal.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.NARROW_FORMAT, locale)
                ?.takeIf { it.isNotBlank() }
            ?: cal.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, locale)
                .orEmpty()
                .take(1)
                .uppercase(locale)
    }
}

private fun openUsageAccess(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

private fun openAppDetails(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.parse("package:" + context.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/**
 * Captures the current location: uses a recent last-known fix if available, otherwise actively
 * requests a fresh one (so it still works when there's no cached fix). Async — [onResult] fires
 * on the main thread once a fix arrives. Needs Location permission.
 */
@SuppressLint("MissingPermission")
private fun requestCurrentLocation(context: Context, onResult: (Double, Double) -> Unit) {
    if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) !=
        PackageManager.PERMISSION_GRANTED
    ) {
        openAppDetails(context)
        return
    }
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ?: return
    val gps = LocationManager.GPS_PROVIDER
    val net = LocationManager.NETWORK_PROVIDER
    val last = runCatching { lm.getLastKnownLocation(gps) ?: lm.getLastKnownLocation(net) }.getOrNull()
    if (last != null) {
        onResult(last.latitude, last.longitude)
        return
    }
    // No cached fix — actively ask for one.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val provider = if (lm.isProviderEnabled(gps)) gps else net
        runCatching {
            lm.getCurrentLocation(provider, null, context.mainExecutor) { loc ->
                loc?.let { onResult(it.latitude, it.longitude) }
            }
        }
    }
}
