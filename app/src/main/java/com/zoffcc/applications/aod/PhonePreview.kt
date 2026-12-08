package com.zoffcc.applications.aod

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

/** Everything the miniature needs, read from the settings once per redraw. */
class PreviewState(
    val stockAod: Boolean,
    val style: String,
    val color: Int,
    val iconSizeDp: Int,
    val gapDp: Int,
    val anchor: String,
    val offsetYDp: Int,
    val offsetXDp: Int,
    val centered: Boolean,
    val clockMode: String,
    val clockSizeDp: Int,
    val clockOffsetDp: Int,
    val visibility: Int,
) {
    companion object {
        fun from(store: PrefStore, stockAod: Boolean = store.bool(Prefs.SHOW_STOCK_AOD)) = PreviewState(
            stockAod = stockAod,
            style = store.string(Prefs.STYLE),
            color = store.int(Prefs.COLOR),
            iconSizeDp = store.int(Prefs.ICON_SIZE_DP),
            gapDp = store.int(Prefs.ICON_GAP_DP),
            anchor = store.string(Prefs.ICON_Y_ANCHOR),
            offsetYDp = store.int(Prefs.ICON_OFFSET_Y_DP),
            offsetXDp = store.int(Prefs.ICON_OFFSET_X_DP),
            centered = store.bool(Prefs.ICON_CENTER_H),
            clockMode = store.string(Prefs.CLOCK_MODE),
            clockSizeDp = store.int(Prefs.CLOCK_TIME_SIZE_DP),
            clockOffsetDp = store.int(Prefs.CLOCK_TIME_OFFSET_DP),
            visibility = store.int(Prefs.AOD_VISIBILITY),
        )
    }
}

private const val PHONE_W = 412f   // a typical phone, in dp
private const val PHONE_H = 915f
private const val CAMERA_BOTTOM = 44f

private val DEMO_COLORS = listOf(0xFF25D366.toInt(), 0xFF2979FF.toInt(), 0xFFFFC400.toInt(), 0xFFFF3D00.toInt())

/**
 * A miniature always-on screen: the phone's own clock (when the stock AOD
 * stays visible) and AoD's items where the settings put them. Approximate on
 * purpose -- it explains the settings, the phone shows the real thing.
 */
@Composable
fun PhonePreview(
    state: PreviewState,
    modifier: Modifier = Modifier,
    pkgs: List<String> = emptyList(),
) {
    BoxWithConstraints(
        modifier
            .aspectRatio(PHONE_W / PHONE_H)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black)
            .border(2.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp)),
    ) {
        val s = maxWidth.value / PHONE_W
        fun d(v: Float): Dp = (v * s).dp
        val density = LocalDensity.current
        val alpha = (state.visibility.coerceIn(0, 100) / 100f).coerceAtLeast(0.15f)
        val now = Date()

        // camera hole
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = d(18f))
                .size(d(14f).coerceAtLeast(3.dp))
                .clip(CircleShape)
                .background(Color(0xFF2A2A2A)),
        )

        if (state.stockAod) {
            // the phone's own always-on clock, roughly where a Pixel draws it
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = d(150f)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    DateFormat.getTimeInstance(DateFormat.SHORT).format(now),
                    color = Color(0xFFBDBDBD),
                    fontWeight = FontWeight.Light,
                    fontSize = with(density) { d(96f).toSp() },
                )
                Text(
                    DateFormat.getDateInstance(DateFormat.MEDIUM).format(now),
                    color = Color(0xFF8A8A8A),
                    fontSize = with(density) { d(26f).toSp() },
                )
            }
        }

        val iconsStyle = state.style == Prefs.STYLE_ICONS
        val n = if (pkgs.isNotEmpty()) pkgs.size.coerceAtMost(4) else 3
        val size = state.iconSizeDp.toFloat()
        val gap = state.gapDp.toFloat()
        val rowW = n * size + (n - 1) * gap
        val top = when (state.anchor) {
            Prefs.ICON_Y_TOP -> state.offsetYDp.toFloat()
            Prefs.ICON_Y_BOTTOM -> PHONE_H - state.offsetYDp - size
            else -> CAMERA_BOTTOM + state.offsetYDp
        }
        val ownClock = !state.stockAod && iconsStyle && state.clockMode != Prefs.CLOCK_NONE
        val clockH = if (ownClock) state.clockSizeDp + state.clockOffsetDp.toFloat() else 0f
        val iconsTop = (top + clockH).coerceIn(0f, PHONE_H - size)
        val left = if (state.centered) (PHONE_W - rowW) / 2f + state.offsetXDp
        else 16f + state.offsetXDp.coerceAtLeast(0)

        if (iconsStyle) {
            if (ownClock) {
                Text(
                    if (state.clockMode == Prefs.CLOCK_DATE)
                        DateFormat.getDateInstance(DateFormat.MEDIUM).format(now)
                    else DateFormat.getTimeInstance(DateFormat.SHORT).format(now),
                    color = Color.White.copy(alpha = alpha),
                    fontSize = with(density) { d(state.clockSizeDp.toFloat()).toSp() },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = d(top.coerceAtLeast(0f))),
                )
            }
            Row(
                Modifier.offset(x = d(left.coerceIn(0f, PHONE_W - rowW)), y = d(iconsTop)),
                horizontalArrangement = Arrangement.spacedBy(d(gap)),
            ) {
                for (i in 0 until n) {
                    if (pkgs.isNotEmpty()) {
                        AppIcon(pkgs[i], d(size), Modifier)
                    } else {
                        Box(
                            Modifier
                                .size(d(size))
                                .clip(CircleShape)
                                .background(Color(DEMO_COLORS[i % DEMO_COLORS.size]).copy(alpha = alpha)),
                        )
                    }
                }
            }
        } else {
            val c = Color(state.color).copy(alpha = alpha)
            when (state.style) {
                Prefs.STYLE_RING -> Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = d(8f))
                        .size(d(34f))
                        .border(d(4f).coerceAtLeast(1.dp), c, CircleShape),
                )
                Prefs.STYLE_EDGE -> Box(
                    Modifier
                        .fillMaxSize()
                        .border(d(8f).coerceAtLeast(1.dp), c, RoundedCornerShape(18.dp)),
                )
                else -> Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = d(70f))
                        .size(d(18f).coerceAtLeast(3.dp))
                        .clip(CircleShape)
                        .background(c),
                )
            }
        }
    }
}
