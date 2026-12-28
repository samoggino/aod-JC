package com.zoffcc.applications.aod

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Packages of the notifications showing now, for the previews. */
val LocalNotifPkgs = compositionLocalOf { emptyList<String>() }

/** Everything the miniature needs, read from the settings once per redraw. */
class PreviewState(
    val stockAod: Boolean,
    val blackoutFull: Boolean,
    val style: String,
    val color: Int,
    val tint: String,
    val plate: Boolean,
    val iconSizeDp: Int,
    val gapDp: Int,
    val rowGapDp: Int,
    val perRow: Int,
    val maxIcons: Int,
    val anchor: String,
    val offsetYDp: Int,
    val offsetXDp: Int,
    val centered: Boolean,
    val lastRowCentered: Boolean,
    val count: Boolean,
    val countAlways: Boolean,
    val countSizeDp: Int,
    val countBadge: Boolean,
    val clockMode: String,
    val clockAboveDp: Float,
    val clockFace: String,
    val faceSizeDp: Int,
    val faceWidth: Int,
    val timeSizeDp: Int,
    val timeFont: String,
    val timeAlign: String,
    val timeOffsetDp: Int,
    val dateSizeDp: Int,
    val dateFont: String,
    val dateAlign: String,
    val dateOffsetDp: Int,
    val visibility: Int,
    val iconVisibility: Int,
    val fpSpot: Boolean,
    val fpSpotY: Float,
) {
    companion object {
        fun from(store: PrefStore, stockAod: Boolean = store.bool(Prefs.SHOW_STOCK_AOD)): PreviewState {
            val place = AodModes.place(store, stockAod)
            // over the phone's AOD, AoD's own clock is never drawn
            return from(store, stockAod, place, if (stockAod) Prefs.CLOCK_NONE else place.clockMode)
        }

        private fun from(store: PrefStore, stockAod: Boolean, place: AodModes.Place, clockMode: String) = PreviewState(
            stockAod = stockAod,
            blackoutFull = store.bool(Prefs.BLACKOUT_FULL),
            style = store.string(Prefs.STYLE),
            color = store.int(Prefs.COLOR),
            tint = store.string(Prefs.ICON_TINT),
            plate = store.bool(Prefs.ICON_PLATE),
            iconSizeDp = store.int(Prefs.ICON_SIZE_DP),
            gapDp = store.int(Prefs.ICON_GAP_DP),
            rowGapDp = store.int(Prefs.ICON_ROW_GAP_DP),
            perRow = store.int(Prefs.ICON_PER_ROW),
            maxIcons = store.int(Prefs.ICON_MAX),
            anchor = place.anchor,
            offsetYDp = place.offsetYDp,
            offsetXDp = store.int(Prefs.ICON_OFFSET_X_DP),
            centered = store.bool(Prefs.ICON_CENTER_H),
            lastRowCentered = store.bool(Prefs.ICON_LAST_ROW_CENTER),
            count = store.bool(Prefs.ICON_COUNT),
            countAlways = store.bool(Prefs.ICON_COUNT_ALWAYS),
            countSizeDp = store.int(Prefs.ICON_COUNT_SIZE_DP),
            countBadge = store.bool(Prefs.ICON_COUNT_BADGE),
            clockMode = clockMode,
            clockAboveDp = AodModes.clockAboveDp(store, clockMode),
            clockFace = store.string(Prefs.CLOCK_FACE),
            faceSizeDp = store.int(Prefs.CLOCK_FACE_SIZE_DP),
            faceWidth = store.int(Prefs.CLOCK_FACE_WIDTH),
            timeSizeDp = store.int(Prefs.CLOCK_TIME_SIZE_DP),
            timeFont = store.string(Prefs.CLOCK_TIME_FONT),
            timeAlign = store.string(Prefs.CLOCK_TIME_ALIGN),
            timeOffsetDp = store.int(Prefs.CLOCK_TIME_OFFSET_DP),
            dateSizeDp = store.int(Prefs.CLOCK_DATE_SIZE_DP),
            dateFont = store.string(Prefs.CLOCK_DATE_FONT),
            dateAlign = store.string(Prefs.CLOCK_DATE_ALIGN),
            dateOffsetDp = store.int(Prefs.CLOCK_DATE_OFFSET_DP),
            visibility = store.int(Prefs.AOD_VISIBILITY),
            iconVisibility = store.int(
                if (store.bool(Prefs.ICON_VISIBILITY_OWN)) Prefs.ICON_VISIBILITY else Prefs.AOD_VISIBILITY,
            ),
            fpSpot = store.bool(Prefs.FP_SPOT) && !stockAod && store.bool(Prefs.BLACKOUT_FULL),
            fpSpotY = store.int(Prefs.FP_SPOT_Y) / 1000f,
        )
    }
}

/** Never fully invisible in the preview, so the layout can still be seen. */
private fun previewAlpha(visibility: Int): Float =
    (visibility.coerceIn(0, 100) / 100f).coerceAtLeast(0.15f)

internal const val PHONE_W = 412f   // a typical phone, in dp
internal const val PHONE_H = 915f
// where the camera anchor starts, as in GlowRendererView
internal const val CAMERA_ANCHOR = PHONE_H * 0.10f
internal const val SIDE = 16f

private val DEMO_COLORS = listOf(
    0xFF25D366.toInt(), 0xFF2979FF.toInt(), 0xFFFFC400.toInt(),
    0xFFFF3D00.toInt(), 0xFFD500F9.toInt(), 0xFF00E5FF.toInt(),
)
private val DEMO_COUNTS = listOf(3, 1, 12, 2, 1, 5)

private fun fontFor(name: String): FontFamily = when (name) {
    "serif" -> FontFamily.Serif
    "monospace", "ubuntu_sans_mono", "press_start_2p" -> FontFamily.Monospace
    "courgette" -> FontFamily.Cursive
    else -> FontFamily.SansSerif
}

private fun weightFor(name: String): FontWeight = when (name) {
    "light" -> FontWeight.Light
    "medium" -> FontWeight.Medium
    else -> FontWeight.Normal
}

/** One of the large clock faces, drawn by the same code as on the dark
 *  screen. Sized [height] tall, or less when it would pass [maxWidth]. */
@Composable
fun ClockFaceView(style: String, height: Dp, widthAxis: Int, maxWidth: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val face = remember(ctx, density, style, height, widthAxis, maxWidth) {
        with(density) { ClockFace(ctx, style, height.toPx(), widthAxis, maxWidth.toPx()) }
    }
    val cal = Calendar.getInstance()
    val hour = ClockMath.displayHour(
        cal.get(Calendar.HOUR_OF_DAY),
        android.text.format.DateFormat.is24HourFormat(ctx),
    )
    val minute = cal.get(Calendar.MINUTE)
    Canvas(modifier.size(with(density) { face.width().toDp() }, with(density) { face.height().toDp() })) {
        drawIntoCanvas { face.draw(it.nativeCanvas, 0f, 0f, hour, minute) }
    }
}

private fun alignFor(name: String): Alignment = when (name) {
    "left" -> Alignment.TopStart
    "right" -> Alignment.TopEnd
    else -> Alignment.TopCenter
}

/**
 * A miniature always-on screen drawn from the current settings: the phone's
 * own clock (over the stock AOD) or the black field, AoD's clock lines, and
 * the icon block with its rows, spacing, colors and counters. Real icons of
 * the notifications showing now are used when there are any. Still
 * approximate: the phone shows the real thing.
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
        fun sp(v: Float) = with(density) { d(v).toSp() }
        val alpha = previewAlpha(state.visibility)
        val now = Date()
        val timeText = DateFormat.getTimeInstance(DateFormat.SHORT).format(now)
        val dateText = SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(now)

        // what the phone draws itself: its AOD (stock mode) or, with a
        // partial black field, the bottom third left uncovered
        if (state.stockAod) {
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = d(150f)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(dateText, color = Color(0xFF9E9E9E), fontSize = sp(22f))
                Text(timeText, color = Color(0xFFBDBDBD), fontWeight = FontWeight.Light, fontSize = sp(92f))
            }
        }
        if (state.stockAod || !state.blackoutFull) {
            // shortcuts of the stock lock screen
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = d(36f), y = d(-36f))
                    .size(d(28f))
                    .clip(CircleShape)
                    .background(Color(0xFF424242)),
            )
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = d(-36f), y = d(-36f))
                    .size(d(28f))
                    .clip(CircleShape)
                    .background(Color(0xFF424242)),
            )
        }
        if (!state.stockAod && !state.blackoutFull) {
            // the lower edge of the black field
            Box(
                Modifier
                    .offset(y = d(PHONE_H * 0.66f))
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color(0xFF303030)),
            )
        }

        // the phone's own fingerprint symbol, or AoD's in its place
        val lit = state.style != Prefs.STYLE_ICONS
        if (state.stockAod || !state.blackoutFull || (state.fpSpot && !lit)) {
            val size = GlowRendererView.FP_SIZE_DP
            Image(
                painterResource(R.drawable.ic_fingerprint),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = d(PHONE_H * state.fpSpotY - size / 2f))
                    .size(d(size))
                    .alpha(if (state.fpSpot) alpha else 0.6f),
            )
        }

        // camera hole
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = d(18f))
                .size(d(14f).coerceAtLeast(3.dp))
                .clip(CircleShape)
                .background(Color(0xFF2A2A2A)),
        )

        if (state.style != Prefs.STYLE_ICONS) {
            LightStyle(state, alpha, ::d)
        } else {
            IconBlock(state, pkgs, alpha, timeText, dateText, ::d, ::sp)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.LightStyle(
    state: PreviewState,
    alpha: Float,
    d: (Float) -> Dp,
) {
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

/** The top of an icon block that leaves the fingerprint symbol free, by the
 *  same rule as GlowRendererView; unchanged when there is no room. */
internal fun clearOfFingerprint(
    top: Float, blockH: Float, left: Float, rowW: Float, spotY: Float, minTop: Float,
): Float {
    val half = GlowRendererView.FP_SIZE_DP / 2f + GlowRendererView.FP_GAP_DP
    if (left >= PHONE_W / 2f + half || left + rowW <= PHONE_W / 2f - half) return top
    val cy = PHONE_H * spotY
    val free = IconMath.clearOf(top, blockH, cy - half, cy + half, minTop, PHONE_H - SIDE)
    return if (free.isNaN()) top else free
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.IconBlock(
    state: PreviewState,
    pkgs: List<String>,
    alpha: Float,
    timeText: String,
    dateText: String,
    d: (Float) -> Dp,
    sp: (Float) -> androidx.compose.ui.unit.TextUnit,
) {
    // ---- geometry, in phone dp
    val total = if (pkgs.isNotEmpty()) pkgs.size else 4
    val n = total.coerceAtMost(state.maxIcons.coerceAtLeast(1))
    val size = state.iconSizeDp.toFloat()
    val gap = state.gapDp.toFloat()
    val fit = ((PHONE_W - 2 * SIDE + gap) / (size + gap)).toInt().coerceAtLeast(1)
    val perRow = (if (state.perRow > 0) state.perRow else fit).coerceAtMost(fit)
    val rows = (n + perRow - 1) / perRow
    val countH = if (state.count) state.countSizeDp + 4f else 0f
    val rowH = size + countH
    val blockH = rows * rowH + (rows - 1) * state.rowGapDp

    val showTime = state.clockMode == Prefs.CLOCK_TIME || state.clockMode == Prefs.CLOCK_TIME_DATE
    val showDate = state.clockMode == Prefs.CLOCK_DATE || state.clockMode == Prefs.CLOCK_TIME_DATE
    val largeFace = ClockFace.isFace(state.clockFace)
    val timeH = if (largeFace) state.faceSizeDp.toFloat() else state.timeSizeDp * 1.2f
    val anchorTop = when (state.anchor) {
        Prefs.ICON_Y_TOP -> state.offsetYDp.toFloat()
        Prefs.ICON_Y_BOTTOM -> PHONE_H - state.offsetYDp - blockH
        else -> CAMERA_ANCHOR + state.offsetYDp
    }
    val clockBase = (anchorTop + if (state.anchor == Prefs.ICON_Y_BOTTOM) 0f else state.clockAboveDp)
        .coerceIn(0f, (PHONE_H - blockH).coerceAtLeast(0f))

    val iconsTop = if (state.fpSpot) {
        val rowW = minOf(perRow, n) * (size + gap) - gap
        val left = IconMath.rowStartX(
            PHONE_W, rowW, rowW, state.centered, false, state.lastRowCentered, state.offsetXDp.toFloat(), SIDE,
        )
        clearOfFingerprint(clockBase, blockH, left, rowW, state.fpSpotY, if (state.clockAboveDp > 0f) clockBase else SIDE)
    } else {
        clockBase
    }

    // ---- AoD's own clock lines, above the icon block. alpha() also clips to
    // its bounds, so it has to come after offset().
    if (showTime && largeFace) {
        ClockFaceView(
            state.clockFace, d(timeH), state.faceWidth, d(PHONE_W - 2 * SIDE),
            Modifier
                .align(alignFor(state.timeAlign))
                .padding(horizontal = d(SIDE))
                .offset(y = d((clockBase - state.timeOffsetDp - timeH).coerceAtLeast(0f)))
                .alpha(alpha),
        )
    } else if (showTime) {
        Text(
            timeText,
            color = Color.White,
            fontFamily = fontFor(state.timeFont),
            fontWeight = weightFor(state.timeFont),
            fontSize = sp(state.timeSizeDp.toFloat()),
            lineHeight = sp(state.timeSizeDp * 1.2f),   // the theme's own would push it down
            maxLines = 1,
            modifier = Modifier
                .align(alignFor(state.timeAlign))
                .padding(horizontal = d(SIDE))
                .offset(y = d((clockBase - state.timeOffsetDp - state.timeSizeDp * 1.2f).coerceAtLeast(0f)))
                .alpha(alpha),
        )
    }
    if (showDate) {
        Text(
            dateText,
            color = Color(0xFFE0E0E0),
            fontFamily = fontFor(state.dateFont),
            fontWeight = weightFor(state.dateFont),
            fontSize = sp(state.dateSizeDp.toFloat()),
            lineHeight = sp(state.dateSizeDp * 1.2f),   // the theme's own would push it down
            maxLines = 1,
            modifier = Modifier
                .align(alignFor(state.dateAlign))
                .padding(horizontal = d(SIDE))
                .offset(y = d((clockBase - state.dateOffsetDp - state.dateSizeDp * 1.2f).coerceAtLeast(0f)))
                .alpha(alpha),
        )
    }

    // ---- the icons, row by row
    val filter: ColorFilter? = when (state.tint) {
        Prefs.ICON_TINT_WHITE -> ColorFilter.tint(Color.White, BlendMode.SrcIn)
        Prefs.ICON_TINT_BLACK -> ColorFilter.tint(Color.Black, BlendMode.SrcIn)
        else -> null
    }
    val black = state.tint == Prefs.ICON_TINT_BLACK
    val plate = state.plate || black
    val fullRowW = perRow * size + (perRow - 1) * gap
    for (r in 0 until rows) {
        val first = r * perRow
        val inRow = minOf(perRow, n - first)
        val rowW = inRow * size + (inRow - 1) * gap
        val left = if (state.centered) {
            val w = if (r == rows - 1 && !state.lastRowCentered) fullRowW else rowW
            (PHONE_W - w) / 2f + state.offsetXDp
        } else {
            SIDE + state.offsetXDp.coerceAtLeast(0)
        }
        Row(
            Modifier
                .offset(
                    x = d(left.coerceIn(0f, (PHONE_W - rowW).coerceAtLeast(0f))),
                    y = d(iconsTop + r * (rowH + state.rowGapDp)),
                )
                .alpha(previewAlpha(state.iconVisibility)),
            horizontalArrangement = Arrangement.spacedBy(d(gap)),
        ) {
            for (i in first until first + inRow) {
                Column(Modifier.width(d(size)), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .size(d(size))
                            .then(
                                if (plate) {
                                    Modifier
                                        .clip(RoundedCornerShape(d(size * 0.25f)))
                                        .background(if (black) Color(0xFFE0E0E0) else Color(0xFF2E2E2E))
                                } else {
                                    Modifier
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        val inner = if (plate) d(size * 0.78f) else d(size)
                        if (pkgs.isNotEmpty()) {
                            AppIcon(pkgs[i], inner, tint = filter)
                        } else {
                            val c = when (state.tint) {
                                Prefs.ICON_TINT_WHITE -> Color.White
                                Prefs.ICON_TINT_BLACK -> Color.Black
                                else -> Color(DEMO_COLORS[i % DEMO_COLORS.size])
                            }
                            Box(
                                Modifier
                                    .size(inner)
                                    .clip(CircleShape)
                                    .background(c),
                            )
                        }
                    }
                    // real counts are not known here: the demo numbers show where they go
                    val num = DEMO_COUNTS[i % DEMO_COUNTS.size]
                    if (state.count && (num > 1 || state.countAlways)) {
                        Text(
                            num.toString(),
                            color = Color.White,
                            fontSize = sp(state.countSizeDp.toFloat()),
                            lineHeight = sp(state.countSizeDp * 1.2f),
                            maxLines = 1,
                            modifier = Modifier
                                .padding(top = d(2f))
                                .then(
                                    if (state.countBadge) {
                                        Modifier
                                            .clip(RoundedCornerShape(d(state.countSizeDp.toFloat())))
                                            .background(Color(0xFF3A3A3A))
                                            .padding(horizontal = d(5f))
                                    } else {
                                        Modifier
                                    },
                                ),
                        )
                    }
                }
            }
        }
    }
}
