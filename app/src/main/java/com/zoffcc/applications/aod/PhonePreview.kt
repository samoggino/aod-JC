package com.zoffcc.applications.aod

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.widget.FrameLayout
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/** The notifications showing now, for the previews. */
class LiveNotifs(val items: List<NotificationItem>, val numbers: Map<String, Int>)

val LocalNotifs = compositionLocalOf { LiveNotifs(emptyList(), emptyMap()) }

/** Width by height of the panel. */
fun panelRatio(c: Context): Float = CutoutLocator.realSize(c).let { it.x.toFloat() / it.y }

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

/** The renderer of the always-on screen at its real size, scaled down. */
private class Miniature(context: Context) : FrameLayout(context) {
    val aod = GlowRendererView(context)

    init {
        addView(aod)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val panel = CutoutLocator.realSize(context)
        aod.measure(
            MeasureSpec.makeMeasureSpec(panel.x, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(panel.y, MeasureSpec.EXACTLY),
        )
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        aod.layout(0, 0, aod.measuredWidth, aod.measuredHeight)
        aod.pivotX = 0f
        aod.pivotY = 0f
        aod.scaleX = (right - left) / aod.measuredWidth.toFloat()
        aod.scaleY = (bottom - top) / aod.measuredHeight.toFloat()
    }
}

/**
 * What the always-on screen would show if the phone went dark now. AoD's part
 * is drawn by the renderer of the overlay itself, from the same settings and
 * notifications; only the phone's own always-on screen, which no app can read,
 * is a sketch. Slider values being tried out show here before they are saved.
 *
 * @param chargeSample show a made-up battery while the phone is not charging
 * @param sample show made-up icons when there is nothing to show, for the
 *               pages where icons are adjusted; [onSample] tells when it does
 */
@Composable
fun PhonePreview(
    store: PrefStore,
    modifier: Modifier = Modifier,
    stockAod: Boolean = store.bool(Prefs.SHOW_STOCK_AOD),
    sample: Boolean = false,
    chargeSample: Boolean = false,
    onSample: (Boolean) -> Unit = {},
) {
    val ctx = LocalContext.current
    val live = LocalNotifs.current
    store.tick
    val shown = store.shown
    val place = AodModes.place(shown, stockAod)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            // the clock, and with it quiet hours and the battery pause
            delay(60_000L - System.currentTimeMillis() % 60_000L + 50L)
            now = System.currentTimeMillis()
        }
    }
    DisposableEffect(Unit) {
        val battery = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                now = System.currentTimeMillis()
            }
        }
        ContextCompat.registerReceiver(
            ctx, battery,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply { addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED) },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { ctx.unregisterReceiver(battery) }
    }
    Box(
        modifier
            .aspectRatio(panelRatio(ctx))
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black)
            .border(2.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp)),
    ) {
        val phoneShows = !store.bool(Prefs.ICONS_ONLY) && (stockAod || !store.bool(Prefs.BLACKOUT_FULL))
        if (phoneShows || !(store.bool(Prefs.ENABLED) || sample)) {
            PhoneAod(now, shown.int(Prefs.FP_SPOT_Y) / 1000f)
        }
        AndroidView(
            factory = { Miniature(it) },
            modifier = Modifier.fillMaxSize(),
            update = {
                store.tick   // any setting may change the picture
                now
                onSample(AodScene.preview(shown.context, it.aod, stockAod, place, live.items, live.numbers, sample, chargeSample))
            },
        )
        // camera hole
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = 4.dp)
                .size(4.dp)
                .clip(CircleShape)
                .background(Color(0xFF2A2A2A)),
        )
    }
}

/** A sketch of the phone's own always-on screen. */
@Composable
private fun BoxScope.PhoneAod(now: Long, fpY: Float) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val s = maxWidth.value / 412f   // a typical phone, in dp
        val h = maxHeight
        fun d(v: Float): Dp = (v * s).dp
        val density = LocalDensity.current
        fun sp(v: Float) = with(density) { d(v).toSp() }
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = d(150f)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(now)),
                color = Color(0xFF9E9E9E), fontSize = sp(22f),
            )
            Text(
                DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(now)),
                color = Color(0xFFBDBDBD), fontWeight = FontWeight.Light, fontSize = sp(92f),
            )
        }
        Image(
            painterResource(R.drawable.ic_fingerprint),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = h * fpY - d(GlowRendererView.FP_SIZE_DP / 2f))
                .size(d(GlowRendererView.FP_SIZE_DP))
                .alpha(0.6f),
        )
        for ((side, x) in listOf(Alignment.BottomStart to 36f, Alignment.BottomEnd to -36f)) {
            Box(
                Modifier
                    .align(side)
                    .offset(x = d(x), y = d(-36f))
                    .size(d(28f))
                    .clip(CircleShape)
                    .background(Color(0xFF424242)),
            )
        }
    }
}
