package com.appblocker.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.appblocker.R
import com.appblocker.data.AppIcons
import com.appblocker.data.AppLocale
import com.appblocker.data.AttemptCounter
import com.appblocker.data.BlockArrangement
import com.appblocker.data.BlockLayouts
import com.appblocker.data.BlockThemes
import com.appblocker.data.Quote
import com.appblocker.data.Quotes
import com.appblocker.data.Reclaimed
import com.appblocker.data.backdropSolid
import com.appblocker.ui.theme.AppBlockerTheme
import com.appblocker.ui.theme.AppGradients
import com.appblocker.ui.theme.pageWidth

/** Full-screen fallback page shown when the instant window overlay can't be drawn. */
class BlockScreenActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pkg = intent.getStringExtra(EXTRA_PACKAGE)
        val title = intent.getStringExtra(EXTRA_TITLE) ?: getString(R.string.block_title)
        val reclaimedMinutes = Reclaimed.minutes(AttemptCounter.totalToday(this))

        val appLabel = pkg?.let { loadLabel(it) }
        val appIcon = pkg?.let { loadIcon(it) }
        val message = intent.getStringExtra(EXTRA_MESSAGE)
            ?: appLabel?.let { getString(R.string.block_app_message, it) }
            ?: getString(R.string.block_generic_message)
        val quote = Quotes.random(this)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goHome()
        })

        setContent {
            val theme = BlockThemes.current(this)
            AppBlockerTheme(darkTheme = !theme.isLight) {
                BlockScreen(
                    theme = theme,
                    appIcon = appIcon,
                    title = title,
                    message = message,
                    reclaimedMinutes = reclaimedMinutes,
                    quote = quote,
                    onClose = ::goHome,
                )
            }
        }
    }

    private fun loadLabel(pkg: String): String? = runCatching {
        val pm = packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrNull()

    private fun loadIcon(pkg: String): Bitmap? = runCatching {
        val drawable: Drawable = packageManager.getApplicationIcon(pkg)
        drawable.toBitmap(96, 96)
    }.getOrNull()

    private fun goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            },
        )
        finish()
    }

    companion object {
        const val EXTRA_PACKAGE = "package"
        const val EXTRA_TITLE = "title"
        const val EXTRA_MESSAGE = "message"
    }
}

/** Fallback block screen mirroring the active [BlockThemes] and [BlockLayouts] choice. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BlockScreen(
    theme: BlockThemes.BlockTheme,
    appIcon: Bitmap?,
    title: String,
    message: String,
    reclaimedMinutes: Int,
    quote: Quote,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val layout = BlockLayouts.current(context)
    val arrangement = BlockArrangement.load(context)
    fun shows(e: BlockArrangement.Element) = e in layout.elements && arrangement.isVisible(e)

    val primaryText = Color(theme.primaryText)
    val secondaryText = Color(theme.secondaryText)
    val accent = Color(theme.accent)
    val hairline = Color(theme.hairline)
    val quoteSize = (Quotes.sizeSpFor(quote.text) * layout.quoteScale).coerceAtLeast(18f)

    val backdropBrush = when (theme.id) {
        "midnight" -> AppGradients.background
        "aurora" -> AppGradients.accent
        else -> SolidColor(Color(theme.backdropSolid()))
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(backdropBrush)
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .pageWidth()
                .fillMaxSize()
                .padding(horizontal = 26.dp, vertical = 28.dp),
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                val pieces = layout.orderedPieces(arrangement).filter { shows(it) }
                val kicker = BlockArrangement.Element.KICKER in pieces
                // Sanctuary keeps the minutes small in its top bar; a hero number is the one thing
                // that look leaves out.
                val smallNumber = layout.appCentred && BlockArrangement.Element.NUMBER in pieces
                if (kicker || smallNumber) {
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (kicker) {
                            Row(
                                // The gap that makes the minutes wrap under it instead of touching it.
                                Modifier.padding(end = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Filled.Shield,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(9.dp))
                                Text(
                                    title,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = primaryText,
                                )
                            }
                        }
                        if (smallNumber) {
                            Text(
                                "$reclaimedMinutes ${stringResource(R.string.block_min_reclaimed_unit)}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = accent,
                            )
                        }
                    }
                    HorizontalDivider(color = hairline)
                }

                // The Quote look has no label of its own, so the title goes under the app's name there.
                val titleUnderApp = title.takeIf { BlockArrangement.Element.KICKER !in layout.elements }
                val body = pieces.filter { it != BlockArrangement.Element.KICKER }
                if (layout.isMonolithCard) {
                    if (body.isNotEmpty()) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(theme.cardFill))
                                .border(1.dp, Color(theme.cardBorder), RoundedCornerShape(20.dp))
                                .padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            body.forEachIndexed { i, piece ->
                                if (i > 0) HorizontalDivider(color = hairline)
                                when (piece) {
                                    BlockArrangement.Element.APP ->
                                        AppContextRow(appIcon, message, titleUnderApp, primaryText, secondaryText, Color(theme.iconRing))
                                    BlockArrangement.Element.QUOTE ->
                                        QuoteBlock(quote, quoteSize, primaryText, theme, layout, arrangement, showRibbon = false)
                                    BlockArrangement.Element.NUMBER ->
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                stringResource(R.string.block_reclaimed_today_short),
                                                fontSize = 16.sp,
                                                color = secondaryText,
                                                modifier = Modifier.weight(1f).padding(end = 12.dp),
                                            )
                                            Text(
                                                "$reclaimedMinutes ${stringResource(R.string.block_min_unit)}",
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = accent,
                                            )
                                        }
                                    BlockArrangement.Element.KICKER -> Unit // above the card
                                }
                            }
                        }
                    }
                } else {
                    body.forEach { piece ->
                        when (piece) {
                            BlockArrangement.Element.NUMBER -> if (!smallNumber) {
                                Column {
                                    Text(
                                        reclaimedMinutes.toString(),
                                        fontSize = 76.sp,
                                        lineHeight = 80.sp,
                                        fontFamily = FontFamily.Serif,
                                        color = primaryText,
                                    )
                                    Text(
                                        stringResource(R.string.block_minutes_reclaimed),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = secondaryText,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                            }
                            BlockArrangement.Element.QUOTE -> QuoteBlock(
                                quote = quote,
                                quoteSize = quoteSize,
                                primaryText = primaryText,
                                theme = theme,
                                layout = layout,
                                arrangement = arrangement,
                                showRibbon = !layout.appCentred,
                            )
                            BlockArrangement.Element.APP -> AppContextRow(
                                appIcon, message, titleUnderApp, primaryText, secondaryText,
                                Color(theme.iconRing), centred = layout.appCentred,
                            )
                            BlockArrangement.Element.KICKER -> Unit // in the top bar
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            val btnShape = RoundedCornerShape(14.dp)
            val btnFill = if (layout.contrastButton) SolidColor(Color(theme.contrastButton))
            else if (theme.gradientButton) Brush.verticalGradient(
                listOf(Color(0xFF3B82F6), Color(0xFF2563EB), Color(0xFF1D4ED8)),
            )
            else SolidColor(Color(theme.button))
            val btnText = Color(if (layout.contrastButton) theme.contrastButtonText else theme.buttonText)

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(btnShape)
                    .background(btnFill)
                    .border(1.dp, Color.White.copy(alpha = 0.2f), btnShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.block_got_it),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = btnText,
                )
            }
        }
    }
}

@Composable
private fun QuoteBlock(
    quote: Quote,
    quoteSize: Float,
    primaryText: Color,
    theme: BlockThemes.BlockTheme,
    layout: BlockLayouts.BlockLayout,
    arrangement: BlockArrangement.Arrangement,
    showRibbon: Boolean,
) {
    val quoteTextAlign = when (arrangement.quoteAlign) {
        BlockArrangement.QuoteAlign.LEFT -> TextAlign.Start
        BlockArrangement.QuoteAlign.CENTRE -> TextAlign.Center
        BlockArrangement.QuoteAlign.RIGHT -> TextAlign.End
        BlockArrangement.QuoteAlign.DEFAULT ->
            if (layout.appCentred) TextAlign.Center else TextAlign.Start
    }
    val authorAlign = when (arrangement.quoteAlign) {
        BlockArrangement.QuoteAlign.LEFT -> Alignment.Start
        BlockArrangement.QuoteAlign.CENTRE -> Alignment.CenterHorizontally
        BlockArrangement.QuoteAlign.RIGHT -> Alignment.End
        BlockArrangement.QuoteAlign.DEFAULT ->
            if (layout.appCentred) Alignment.CenterHorizontally else Alignment.Start
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        if (showRibbon) {
            Box(
                Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(theme.accent),
                                Color(theme.accentGradientEnd ?: theme.accent),
                            ),
                        ),
                    ),
            )
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                quote.text,
                fontSize = quoteSize.sp,
                lineHeight = (quoteSize * 1.22f).sp,
                fontFamily = FontFamily.Serif,
                color = primaryText,
                textAlign = quoteTextAlign,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "— ${quote.author}",
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                style = TextStyle(
                    brush = theme.accentGradientEnd?.let {
                        Brush.linearGradient(listOf(Color(theme.accent), Color(it)))
                    } ?: SolidColor(Color(theme.accent)),
                ),
                modifier = Modifier.align(authorAlign).padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun AppContextRow(
    appIcon: Bitmap?,
    message: String,
    title: String?,
    primaryText: Color,
    secondaryText: Color,
    iconRing: Color,
    centred: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (centred) Arrangement.Center else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val iconModifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .border(1.5.dp, iconRing, CircleShape)
        if (appIcon != null) {
            Image(
                bitmap = appIcon.asImageBitmap(),
                contentDescription = null,
                modifier = iconModifier,
            )
        } else {
            Image(
                painter = painterResource(AppIcons.current(LocalContext.current).previewRes),
                contentDescription = null,
                modifier = iconModifier,
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f, fill = !centred)) {
            Text(
                message,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                color = primaryText,
            )
            if (title != null) Text(title, fontSize = 16.sp, color = secondaryText)
        }
    }
}
