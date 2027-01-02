package com.zoffcc.applications.aod

import android.content.Context
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

/** What can be moved, and the settings that hold its place and size. */
enum class AodItem(val id: Int, val title: Int, val summary: Int, val x: String, val y: String) {
    CLOCK(GlowRendererView.ITEM_CLOCK, R.string.ui_lay_clock, R.string.ui_lay_clock_sum,
        Prefs.CLOCK_X_DP, Prefs.CLOCK_Y_DP),
    ICONS(GlowRendererView.ITEM_ICONS, R.string.ui_lay_icons, R.string.ui_lay_icons_sum,
        Prefs.ICON_OFFSET_X_DP, Prefs.ICON_OFFSET_Y_DP),
    BATTERY(GlowRendererView.ITEM_CHARGE, R.string.ui_lay_battery, R.string.ui_lay_battery_sum,
        Prefs.CHARGE_X_DP, Prefs.CHARGE_Y_DP),
    SONG(GlowRendererView.ITEM_SONG, R.string.ui_lay_song, R.string.ui_lay_song_sum,
        Prefs.NOW_PLAYING_X_DP, Prefs.NOW_PLAYING_Y),
    ALARM(GlowRendererView.ITEM_ALARM, R.string.ui_lay_alarm, R.string.ui_next_alarm_sum,
        Prefs.NEXT_ALARM_X_DP, Prefs.NEXT_ALARM_Y_DP),
    DOT(GlowRendererView.ITEM_DOT, R.string.ui_lay_dot, R.string.ui_lay_dot_sum,
        Prefs.BATTERY_DOT_X_DP, Prefs.BATTERY_DOT_Y_DP),
}

/** Which part of the frame the finger holds: (0, 0) is the inside, a corner
 *  resizes, a side (sy = 0) changes the width of the digits. */
class Grab(val item: AodItem, val sx: Int = 0, val sy: Int = 0) {
    val moves get() = sx == 0 && sy == 0
}

/**
 * Turns drags on the preview into trial values of the settings. It asks a
 * renderer of its own where everything ends up, so the rules of the
 * always-on screen (nothing on the fingerprint symbol, nothing on top of
 * something else) hold while dragging too. All lengths are panel pixels.
 */
class LayoutEditor(private val context: Context, private val store: PrefStore) {
    private val probe = GlowRendererView(context)
    private val density = context.resources.displayMetrics.density
    val panel = CutoutLocator.realSize(context)
    var live = LiveNotifs(emptyList(), emptyMap())

    /** Lays everything out with the values on trial. */
    fun place() {
        val shown = store.shown
        val stock = shown.bool(Prefs.SHOW_STOCK_AOD)
        AodScene.preview(shown.context, probe, stock, AodModes.place(shown, stock),
            live.items, live.numbers, true, true)
    }

    fun bounds(item: AodItem): RectF? = RectF().takeIf { probe.itemBounds(item.id, it) }

    private fun face() = ClockFace.isFace(store.string(Prefs.CLOCK_FACE)) &&
        ClockMath.showTime(store.string(Prefs.CLOCK_MODE))

    /** Only these digits have a width of their own. */
    fun hasSides(item: AodItem) = item == AodItem.CLOCK && face() &&
        store.string(Prefs.CLOCK_FACE) == Prefs.FACE_CHUNKY

    fun sizeKey(item: AodItem): String = when (item) {
        AodItem.CLOCK -> when {
            face() -> Prefs.CLOCK_FACE_SIZE_DP
            ClockMath.showTime(store.string(Prefs.CLOCK_MODE)) -> Prefs.CLOCK_TIME_SIZE_DP
            else -> Prefs.CLOCK_DATE_SIZE_DP
        }
        AodItem.ICONS -> Prefs.ICON_SIZE_DP
        AodItem.BATTERY -> Prefs.CHARGE_SIZE
        AodItem.SONG -> Prefs.NOW_PLAYING_SIZE
        AodItem.ALARM -> Prefs.NEXT_ALARM_SIZE
        AodItem.DOT -> Prefs.BATTERY_DOT_SIZE
    }

    private fun tryOut(key: String, value: Float, min: Int? = null) {
        val f = SettingsSchema.find(key)
        val v = SettingsSchema.clamp(f, value.roundToInt())
        store.tryOut(key, if (min != null) v.coerceAtLeast(min) else v)
    }

    // ---- items switched on and off ------------------------------------------------

    /** Where everything is, to put it back there. */
    inner class Places {
        val items = AodItem.entries.associateWith { bounds(it) }
        val base = probe.clockBasePx()
    }

    fun places(): Places {
        place()
        return Places()
    }

    /** After a switch: what moved goes back, what has just come finds room. */
    fun restore(was: Places) {
        // a clock that follows the icons is back in place once they are; only
        // when it is not does it get a height of its own, the second time
        restore(was, first = true)
        restore(was, first = false)
    }

    private fun restore(was: Places, first: Boolean) {
        place()
        val clockWas = was.items[AodItem.CLOCK]
        val clock = bounds(AodItem.CLOCK)
        if (clockWas != null && clock == null && store.shown.int(Prefs.CLOCK_Y_DP) == 0) {
            // it followed the icons: remember where it was
            tryOut(Prefs.CLOCK_Y_DP, clockWas.top / density, min = 1)
        }
        if (clockWas != null && clock != null && abs(probe.clockBasePx() - was.base) > 1f) {
            // the time or the date alone came or went: the other line stays
            if (!first || store.shown.int(Prefs.CLOCK_Y_DP) > 0) {
                tryOut(Prefs.CLOCK_Y_DP, probe.clockYFor(was.base) / density, min = 1)
            }
        }
        if (first && clockWas == null && clock != null) {
            val icons = was.items[AodItem.ICONS]
            val own = store.shown.int(Prefs.CLOCK_Y_DP) * density
            val asked = if (own > 0f || icons == null) own else probe.clockYFor(icons.top)
            if (asked > 0f || icons != null) {
                val top = probe.freeClockTop(asked, icons, own == 0f)
                if (!top.isNaN() && (own == 0f || abs(top - own) > 1f)) {
                    tryOut(Prefs.CLOCK_Y_DP, top / density, min = 1)
                }
            }
        }
        // in the order in which they make room for each other
        for (item in listOf(AodItem.ICONS, AodItem.DOT, AodItem.BATTERY, AodItem.SONG, AodItem.ALARM)) {
            val b = was.items[item] ?: continue
            place()
            val now = bounds(item) ?: continue
            if (abs(now.top - b.top) <= 1f && abs(now.centerX() - b.centerX()) <= 1f) continue
            val size = store.shown.int(Prefs.CHARGE_SIZE)
            val x = store.shown.int(item.x)
            val y = store.shown.int(item.y)
            if (item == AodItem.DOT || item == AodItem.BATTERY || item == AodItem.ALARM) tryOut(item.x, (b.centerX() - panel.x / 2f) / density)
            if (item == AodItem.BATTERY) {
                // squeezed beside the camera it is smaller than its setting
                tryOut(Prefs.CHARGE_SIZE, b.height() * 100f / (ChargeArt.HEIGHT_DP * density))
            }
            setTop(item, b.top, b.height())
            place()
            if (abs((bounds(item) ?: continue).top - b.top) > 1f * density) {
                // its place is taken now: it goes on finding one by itself
                store.tryOut(item.x, x)
                store.tryOut(item.y, y)
                if (item == AodItem.BATTERY) store.tryOut(Prefs.CHARGE_SIZE, size)
            }
        }
        place()
    }

    // ---- one drag -------------------------------------------------------------

    private var grab: Grab? = null
    private var start = RectF()
    private var startX = 0
    private var startSize = 0f
    /** Width of the digits for each step of their setting. */
    private var widths: List<Pair<Int, Float>> = emptyList()
    private var startIcons: RectF? = null
    private var ownHeight = true

    /** The dragged item stands exactly in the middle: the page shows a line. */
    var centered by mutableStateOf(false)
        private set

    fun begin(g: Grab) {
        place()
        val clock = bounds(AodItem.CLOCK)
        if (clock != null && (g.item == AodItem.CLOCK || g.item == AodItem.ICONS) &&
            store.shown.int(Prefs.CLOCK_Y_DP) == 0
        ) {
            // the clock was following the icons: from here on each stands alone
            tryOut(Prefs.CLOCK_Y_DP, clock.top / density, min = 1)
            place()
        }
        start = bounds(g.item) ?: return
        grab = g
        startX = store.shown.int(g.item.x)
        startIcons = bounds(AodItem.ICONS)
        if (g.sx != 0 && g.sy == 0) {
            val h = store.shown.int(Prefs.CLOCK_FACE_SIZE_DP) * density
            widths = (25..150 step 5).map { it to ClockFace(context, Prefs.FACE_CHUNKY, h, it, 0f).width() }
        }
        // the light goes with the icons until it is given a size
        startSize = if (g.item == AodItem.DOT) start.width() / density
        else store.shown.int(sizeKey(g.item)).toFloat()
        ownHeight = g.item !in setOf(AodItem.BATTERY, AodItem.DOT, AodItem.ALARM) || store.shown.int(g.item.y) > 0
    }

    /** The finger is this far from where it started. [from] is that place. */
    fun drag(from: Offset, by: Offset) {
        val g = grab ?: return
        when {
            g.moves -> move(g.item, by)
            g.sy == 0 -> {
                val w = start.width() + 2f * g.sx * by.x
                widths.minByOrNull { abs(it.second - w) }?.let { store.tryOut(Prefs.CLOCK_FACE_WIDTH, it.first) }
                place()
            }
            else -> resize(g, from, by)
        }
    }

    private fun move(item: AodItem, by: Offset) {
        var cx = start.centerX() + by.x
        centered = abs(cx - panel.x / 2f) < 8f * density
        if (centered) cx = panel.x / 2f
        setX(item, cx)
        setTop(item, (start.top + by.y).coerceIn(0f, (panel.y - start.height()).coerceAtLeast(0f)), start.height())
        place()
    }

    private fun resize(g: Grab, from: Offset, by: Offset) {
        // the middle of the opposite edge stays where it is
        val fixed = Offset(start.centerX(), if (g.sy > 0) start.top else start.bottom)
        val k = (from + by - fixed).getDistance() / (from - fixed).getDistance().coerceAtLeast(1f)
        val key = sizeKey(g.item)
        when {
            g.item == AodItem.ICONS ->
                store.tryOut(key, IconSize.dp(IconSize.nearestIndex((startSize * k).roundToInt())))
            // the date in the frame keeps its size
            key == Prefs.CLOCK_FACE_SIZE_DP -> tryOut(key, startSize + start.height() / density * (k - 1f))
            else -> tryOut(key, startSize * k, min = if (key == Prefs.CHARGE_SIZE) 40 else 4)
        }
        place()
        val b = bounds(g.item) ?: return
        if (ownHeight) setTop(g.item, if (g.sy > 0) start.top else start.bottom - b.height(), b.height())
        if (g.item == AodItem.CLOCK) {
            // a taller clock must not push the icons down
            startIcons?.let { setTop(AodItem.ICONS, it.top, it.height()) }
        }
        place()
    }

    /** Keeps where the item really went, not where the finger wanted it. */
    fun end() {
        val g = grab ?: return
        grab = null
        centered = false
        if (!g.moves) return
        val b = bounds(g.item) ?: return
        if (abs(b.top - start.top) > 1f) setTop(g.item, b.top, b.height())
        setX(g.item, b.centerX())
        place()
    }

    private fun setX(item: AodItem, cx: Float) {
        // the clock and the icons count from their alignment, the rest from the middle
        val v = if (item == AodItem.CLOCK || item == AodItem.ICONS) startX + (cx - start.centerX()) / density
        else (cx - panel.x / 2f) / density
        tryOut(item.x, v)
    }

    private fun setTop(item: AodItem, top: Float, height: Float) {
        when (item) {
            // 0 would mean "finds its own height"
            AodItem.CLOCK, AodItem.BATTERY, AodItem.ALARM -> tryOut(item.y, top / density, min = 1)
            AodItem.DOT -> tryOut(item.y, (top + height / 2f) / density, min = 1)
            AodItem.ICONS -> tryOut(item.y, probe.iconOffsetFor(top) / density)
            AodItem.SONG -> tryOut(item.y, (top + height / 2f) * 1000f / panel.y)
        }
    }

    /** Back to the default place and size, on trial like everything else. */
    fun reset(item: AodItem) {
        val keys = listOf(item.x, item.y, sizeKey(item)) +
            if (hasSides(item)) listOf(Prefs.CLOCK_FACE_WIDTH) else emptyList()
        for (k in keys) store.tryOut(k, SettingsSchema.defInt(k))
    }

    // ---- touch -------------------------------------------------------------------

    /** The frame around an item, never too small for its handles. */
    fun frame(b: RectF, scale: Float, uiDensity: Float): Rect {
        val min = 34f * uiDensity / scale
        val pad = 6f * uiDensity / scale
        val w = maxOf(b.width() + 2 * pad, min) / 2f
        val h = maxOf(b.height() + 2 * pad, min) / 2f
        return Rect(b.centerX() - w, b.centerY() - h, b.centerX() + w, b.centerY() + h)
    }

    fun handles(item: AodItem, f: Rect): List<Pair<Grab, Offset>> {
        val corners = listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1).map { (sx, sy) ->
            Grab(item, sx, sy) to Offset(if (sx < 0) f.left else f.right, if (sy < 0) f.top else f.bottom)
        }
        if (!hasSides(item)) return corners
        return corners + listOf(-1, 1).map { Grab(item, it, 0) to Offset(if (it < 0) f.left else f.right, f.center.y) }
    }

    fun grabAt(p: Offset, selected: AodItem?, scale: Float, uiDensity: Float): Grab? {
        val b = selected?.let { bounds(it) }
        if (selected != null && b != null) {
            val f = frame(b, scale, uiDensity)
            // half of a small frame is left to move it
            val reach = minOf(20f * uiDensity / scale, minOf(f.width, f.height) * 0.4f).coerceAtLeast(12f * uiDensity / scale)
            handles(selected, f).map { (g, at) -> g to (at - p).getDistance() }
                .filter { it.second <= reach }.minByOrNull { it.second }?.let { return it.first }
            if (f.contains(p)) return Grab(selected)
        }
        return AodItem.entries.mapNotNull { i -> bounds(i)?.let { i to frame(it, scale, uiDensity) } }
            .filter { it.second.contains(p) }
            .minByOrNull { it.second.width * it.second.height }
            ?.let { Grab(it.first) }
    }
}

/** Settings that put an item on the screen or take it away. */
private val ITEM_SWITCHES = setOf(
    Prefs.CLOCK_MODE, Prefs.CHARGE_ANIM, Prefs.NOW_PLAYING, Prefs.BATTERY_LIGHT, Prefs.FP_SPOT,
    Prefs.NEXT_ALARM,
)

/**
 * Makes a change; when it switches an item on or off, all the others stay
 * exactly where they are. That is saved together with the change. Places
 * still on trial stay on trial, and in place too.
 */
fun keepPlaces(store: PrefStore, live: LiveNotifs, key: String, change: () -> Unit) {
    if (key !in ITEM_SWITCHES) return change()
    val editor = LayoutEditor(store.context, store)
    editor.live = live
    val trials = store.trials.toMap()
    val onTrial = if (trials.isEmpty()) null else editor.places()
    store.trials.clear()
    val saved = editor.places()
    change()
    editor.restore(saved)
    store.trials.keys.toList().forEach(store::confirm)
    if (onTrial == null) return
    trials.forEach { (k, v) -> store.tryOut(k, v) }
    editor.restore(onTrial)
}

/** Drag the items of the always-on screen to where they should be. */
@Composable
internal fun LayoutPage(store: PrefStore) {
    val ctx = LocalContext.current
    val live = LocalNotifs.current
    val editor = remember(store) { LayoutEditor(ctx, store) }
    var selectedName by rememberSaveable { mutableStateOf(AodItem.CLOCK.name) }
    val selected = AodItem.valueOf(selectedName)
    val stock = store.bool(Prefs.SHOW_STOCK_AOD)

    IconsOnlyNote(store)
    if (store.string(Prefs.STYLE) != Prefs.STYLE_ICONS) {
        FixRow(stringResource(R.string.ui_lay_style), stringResource(R.string.ui_warn_style_fix)) {
            store.set(Prefs.STYLE, Prefs.STYLE_ICONS)
        }
    }
    SmallCaption(stringResource(R.string.ui_lay_hint), Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
    Row(
        Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (i in AodItem.entries) {
            FilterChip(selected = i == selected, onClick = { selectedName = i.name },
                label = { Text(stringResource(i.title)) })
        }
    }

    // room for the buttons below without scrolling
    val width = (LocalConfiguration.current.screenHeightDp * 0.60f * panelRatio(ctx)).coerceIn(160f, 340f).dp
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.width(width)) {
            PhonePreview(store, Modifier.fillMaxWidth(), sample = true, chargeSample = true)
            Frames(store, editor, live, selected, Modifier.matchParentSize()) { selectedName = it.name }
        }
    }
    val changed = store.trials.isNotEmpty()
    if (changed) {
        SmallCaption(stringResource(R.string.ui_preview_trial), Modifier.fillMaxWidth().padding(horizontal = 24.dp))
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
    ) {
        OutlinedButton(onClick = { store.trials.clear() }, enabled = changed) {
            Text(stringResource(R.string.ui_cancel))
        }
        Button(onClick = { store.trials.keys.toList().forEach(store::confirm) }, enabled = changed) {
            Text(stringResource(R.string.ui_slider_confirm))
        }
    }
    ItemCard(store, editor, selected, stock)
}

/** The frames over the preview, and the finger. */
@Composable
private fun Frames(
    store: PrefStore,
    editor: LayoutEditor,
    live: LiveNotifs,
    selected: AodItem,
    modifier: Modifier,
    onSelect: (AodItem) -> Unit,
) {
    val current by androidx.compose.runtime.rememberUpdatedState(selected)
    val select by androidx.compose.runtime.rememberUpdatedState(onSelect)
    // seen on black in both themes
    val accent = MaterialTheme.colorScheme.let { if (it.primary.luminance() > 0.35f) it.primary else it.inversePrimary }
    store.tick
    store.trials.toMap()        // a new trial moves the frames
    editor.live = live
    editor.place()
    val places = AodItem.entries.mapNotNull { i -> editor.bounds(i)?.let { i to it } }
    Canvas(
        modifier.pointerInput(editor) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val s = size.width / editor.panel.x.toFloat()
                val from = down.position / s
                // null: not on an item, the page scrolls
                val grab = editor.grabAt(from, current, s, density) ?: return@awaitEachGesture
                val first = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                select(grab.item)
                if (first == null) return@awaitEachGesture
                editor.begin(grab)
                var by = first.position - down.position
                editor.drag(from, by / s)
                try {
                    drag(first.id) {
                        by += it.positionChange()
                        it.consume()
                        editor.drag(from, by / s)
                    }
                } finally {
                    editor.end()
                }
            }
        }.fillMaxSize(),
    ) {
        val s = size.width / editor.panel.x
        fun at(r: Rect) = Rect(r.left * s, r.top * s, r.right * s, r.bottom * s)
        val round = CornerRadius(8.dp.toPx())
        if (editor.centered) {
            drawLine(accent.copy(alpha = 0.7f), Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 1.dp.toPx())
        }
        for ((item, b) in places) {
            val f = at(editor.frame(b, s, density))
            if (item != selected) {
                drawRoundRect(Color.White.copy(alpha = 0.35f), f.topLeft, Size(f.width, f.height), round,
                    Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))
                continue
            }
            drawRoundRect(accent, f.topLeft, Size(f.width, f.height), round, Stroke(2.dp.toPx()))
            for ((_, p) in editor.handles(item, editor.frame(b, s, density))) {
                drawCircle(Color.Black, 6.5.dp.toPx(), p * s)
                drawCircle(accent, 5.dp.toPx(), p * s)
            }
        }
    }
}

/** What the chosen item is, its switch, and the way back to the default. */
@Composable
private fun ItemCard(store: PrefStore, editor: LayoutEditor, item: AodItem, stock: Boolean) {
    // over the phone's own screen AoD draws only the icons and their light
    val phone = stock && item != AodItem.ICONS && item != AodItem.DOT
    val songPhone = item == AodItem.SONG && !store.bool(Prefs.BLACKOUT_FULL)
    val live = LocalNotifs.current
    val title = stringResource(item.title)
    val summary = when {
        phone -> stringResource(R.string.ui_not_with_stock)
        songPhone -> stringResource(R.string.ui_now_playing_phone)
        else -> stringResource(item.summary)
    }
    SettingsGroup(null) {
        when (item) {
            AodItem.ICONS -> NoteRow(summary)
            AodItem.CLOCK -> SwitchRow(title, summary, store.string(Prefs.CLOCK_MODE) != Prefs.CLOCK_NONE,
                { on ->
                    keepPlaces(store, live, Prefs.CLOCK_MODE) {
                        store.set(Prefs.CLOCK_MODE, if (on) Prefs.CLOCK_TIME_DATE else Prefs.CLOCK_NONE)
                    }
                }, enabled = !phone)
            AodItem.BATTERY -> PrefSwitch(store, Prefs.CHARGE_ANIM, title, summary, enabled = !phone)
            AodItem.SONG -> PrefSwitch(store, Prefs.NOW_PLAYING, title, summary, enabled = !phone && !songPhone)
            AodItem.ALARM -> PrefSwitch(store, Prefs.NEXT_ALARM, title, summary, enabled = !phone)
            AodItem.DOT -> PrefSwitch(store, Prefs.BATTERY_LIGHT, title, summary)
        }
        Column(Modifier.fillMaxWidth().padding(end = 12.dp), horizontalAlignment = Alignment.End) {
            TextButton(onClick = { editor.reset(item) }) { Text(stringResource(R.string.ui_slider_reset)) }
        }
    }
}
