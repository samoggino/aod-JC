package com.zoffcc.applications.aod

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration
import kotlin.math.abs

/** Dragging and resizing the items of the always-on screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h923dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LayoutPageTest {
    private lateinit var store: PrefStore
    private lateinit var ed: LayoutEditor
    private var d = 1f

    @Before
    fun setUp() {
        store = PrefStore(ApplicationProvider.getApplicationContext())
        d = store.context.resources.displayMetrics.density
        fresh()
    }

    /** Compose keeps one flag per process for "a change is being announced": a
     *  test that ends in between would leave the next one deaf to changes. */
    @After
    fun settleCompose() = shadowOf(android.os.Looper.getMainLooper()).idle()

    /** The owner's set-up: Pixel clock, everything switched on. */
    private fun fresh(anchor: String = Prefs.ICON_Y_CAMERA) {
        store.trials.clear()
        store.prefs.edit().clear()
            .putString(Prefs.CLOCK_MODE, Prefs.CLOCK_TIME_DATE).putString(Prefs.CLOCK_FACE, Prefs.FACE_CHUNKY)
            .putInt(Prefs.CLOCK_FACE_SIZE_DP, 200).putInt(Prefs.CLOCK_TIME_OFFSET_DP, 61)
            .putInt(Prefs.CLOCK_DATE_OFFSET_DP, 12).putInt(Prefs.CLOCK_DATE_SIZE_DP, 16)
            .putString(Prefs.ICON_Y_ANCHOR, anchor)
            .putBoolean(Prefs.NOW_PLAYING, true).putBoolean(Prefs.BATTERY_LIGHT, true).commit()
        store.refresh()
        ed = LayoutEditor(store.context, store)
        ed.place()
    }

    private fun b(i: AodItem): RectF = ed.bounds(i) ?: throw AssertionError("$i is not shown")

    private fun moveTo(i: AodItem, cx: Float, top: Float) {
        val from = b(i)
        ed.begin(Grab(i))
        // in steps, like a finger
        for (n in 1..5) ed.drag(Offset.Zero, Offset((cx - from.centerX()) * n / 5f, (top - from.top) * n / 5f))
        ed.end()
    }

    private fun near(m: String, a: Float, b: Float, tol: Float = 2f * d) = assertTrue("$m: $a, not $b", abs(a - b) <= tol)

    @Test
    fun everyItemGoesWhereItIsDropped() {
        for (anchor in listOf(Prefs.ICON_Y_CAMERA, Prefs.ICON_Y_TOP, Prefs.ICON_Y_BOTTOM))
        for (i in AodItem.entries) {
            fresh(anchor)
            // the large clock is in the middle: put it up, the others below
            if (i != AodItem.CLOCK) moveTo(AodItem.CLOCK, ed.panel.x / 2f, 80 * d)
            if (i != AodItem.CLOCK && i != AodItem.ICONS) moveTo(AodItem.ICONS, ed.panel.x / 2f, 360 * d)
            val others = AodItem.entries.filter { it != i }.associateWith { b(it) }
            val top = if (i == AodItem.CLOCK) 100 * d else 480 * d
            val cx = ed.panel.x / 2f - 60 * d
            moveTo(i, cx, top)
            near("$anchor $i top", b(i).top, top)
            near("$anchor $i x", b(i).centerX(), cx)
            for ((o, was) in others) {
                // what finds its own place by the others may follow them
                if (o == AodItem.CLOCK || (o == AodItem.ICONS && i != AodItem.CLOCK)) {
                    near("$anchor $i moved $o", b(o).top, was.top)
                }
            }
        }
    }

    @Test
    fun iconsGoAboveTheClockToo() {
        moveTo(AodItem.CLOCK, ed.panel.x / 2f, 330 * d)
        moveTo(AodItem.ICONS, ed.panel.x / 2f, 120 * d)
        near("icons", b(AodItem.ICONS).top, 120 * d)
        near("clock", b(AodItem.CLOCK).top, 330 * d)
    }

    @Test
    fun nothingIsLeftOnTopOfSomethingElse() {
        val r = java.util.Random(7)
        val half = GlowRendererView.FP_SIZE_DP / 2f * d
        for (round in 0 until 100) {
            fresh()
            val log = StringBuilder()
            for (n in 0 until 6) {
                val i = AodItem.entries[r.nextInt(AodItem.entries.size)]
                if (ed.bounds(i) == null) continue
                val x = ed.panel.x * r.nextFloat()
                val y = ed.panel.y * r.nextFloat()
                log.append(" $i@${x.toInt()},${y.toInt()}")
                moveTo(i, x, y)
            }
            val shown = AodItem.entries.mapNotNull { i -> ed.bounds(i)?.let { i.name to it } }.toMutableList()
            val fy = ed.panel.y * 0.73f
            shown += "fingerprint" to RectF(ed.panel.x / 2f - half, fy - half, ed.panel.x / 2f + half, fy + half)
            for (p in shown) for (q in shown) {
                if (p.first >= q.first) continue
                val c = RectF()
                val hit = c.setIntersect(p.second, q.second) && c.height() > 1.5f * d && c.width() > 1.5f * d
                assertFalse("$round$log: ${p.first} ${p.second} on ${q.first} ${q.second}", hit)
            }
            for ((name, s) in shown) {
                assertTrue("$round$log: $name $s off the panel", s.left >= -1 && s.top >= -1 &&
                    s.right <= ed.panel.x + 1 && s.bottom <= ed.panel.y + 1)
            }
        }
    }

    @Test
    fun aCornerResizesAndTheOppositeEdgeStays() {
        for (i in AodItem.entries) for (sy in listOf(-1, 1)) for (grow in listOf(true, false)) {
            fresh()
            moveTo(AodItem.CLOCK, ed.panel.x / 2f, 150 * d)
            if (i != AodItem.CLOCK && i != AodItem.ICONS) moveTo(AodItem.ICONS, ed.panel.x / 2f, 750 * d)
            if (i != AodItem.CLOCK) moveTo(i, ed.panel.x / 2f, 520 * d)
            val was = b(i)
            val icons = b(AodItem.ICONS)
            val corner = Offset(was.right, if (sy > 0) was.bottom else was.top)
            val out = Offset(was.width() / 2f, sy * was.height()) * (if (grow) 0.3f else -0.3f)
            ed.begin(Grab(i, 1, sy))
            ed.drag(corner, out)
            ed.end()
            val now = b(i)
            val m = "$i sy=$sy grow=$grow $was $now"
            assertTrue(m, if (grow) now.height() > was.height() * 1.1f else now.height() < was.height() * 0.95f)
            near(m, if (sy > 0) now.top else now.bottom, if (sy > 0) was.top else was.bottom, 3f * d)
            if (i == AodItem.CLOCK && !grow) near("$m icons", b(AodItem.ICONS).top, icons.top)
        }
    }

    @Test
    fun theDigitsGetWiderAtTheSide() {
        val was = b(AodItem.CLOCK)
        ed.begin(Grab(AodItem.CLOCK, 1, 0))
        ed.drag(Offset(was.right, was.centerY()), Offset(40 * d, 0f))
        ed.end()
        near("width", b(AodItem.CLOCK).width(), was.width() + 80 * d, 12 * d)
        near("height", b(AodItem.CLOCK).height(), was.height())
    }

    @Test
    fun savedOnlyWhenConfirmed() {
        val before = store.prefs.all.toMap()
        moveTo(AodItem.BATTERY, 300f, 1500f)
        moveTo(AodItem.SONG, 500f, 300f)
        assertEquals(before, store.prefs.all)
        store.trials.keys.toList().forEach(store::confirm)
        assertTrue(store.trials.isEmpty())
        assertTrue(Prefs.num(store.context, Prefs.CHARGE_Y_DP) > 0)
        val now = b(AodItem.BATTERY)
        ed.place()
        assertEquals(now, b(AodItem.BATTERY))
        ed.reset(AodItem.BATTERY)
        ed.place()
        store.trials.keys.toList().forEach(store::confirm)
        assertEquals(0, Prefs.num(store.context, Prefs.CHARGE_Y_DP))
    }

    /** Burn-in: the small moves reach items with a place of their own too. */
    @Test
    fun placedItemsStillMoveAgainstBurnIn() {
        moveTo(AodItem.BATTERY, 300f, 1500f)
        moveTo(AodItem.DOT, 800f, 1400f)
        moveTo(AodItem.SONG, 540f, 2000f)
        val v = GlowRendererView(store.context)
        AodScene.preview(store.shown.context, v, false, AodModes.place(store.shown, false),
            emptyList(), emptyMap(), true, true)
        // a full battery: without the balls the picture is still
        v.setCharge(AodScene.Charge(100, false))
        ShadowSystemClock.advanceBy(Duration.ofSeconds(1))
        fun shot() = Bitmap.createBitmap(ed.panel.x, ed.panel.y, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        v.layout(0, 0, ed.panel.x, ed.panel.y)
        val a = shot()
        v.setShift(3f, 2f)
        val c = shot()
        var lit = 0
        for (y in 0 until ed.panel.y - 2 step 3) for (x in 0 until ed.panel.x - 3 step 3) {
            val p = a.getPixel(x, y)
            if (p == c.getPixel(x + 3, y + 2)) { if (p and 0xFFFFFF != 0) lit++ }
            else assertTrue("$x,$y stayed", p == 0xFF000000.toInt() || abs((p and 255) - (c.getPixel(x + 3, y + 2) and 255)) < 90)
        }
        assertTrue("$lit", lit > 1000)
    }

    /** The balls run in from beside the battery, never over the clock there. */
    @Test
    fun theBallsStayOffTheClock() {
        moveTo(AodItem.CLOCK, 300f, 200 * d)
        moveTo(AodItem.BATTERY, 620f, 260 * d)
        val v = GlowRendererView(store.context)
        AodScene.preview(store.shown.context, v, false, AodModes.place(store.shown, false),
            emptyList(), emptyMap(), true, true)
        val clock = b(AodItem.CLOCK)
        for (n in 0 until 8) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(330))
            val bmp = Bitmap.createBitmap(ed.panel.x, ed.panel.y, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(bmp))
            for (y in clock.top.toInt() until clock.bottom.toInt() step 2) for (x in 0..clock.right.toInt() step 2) {
                val p = bmp.getPixel(x, y)
                val green = (p shr 8 and 255) - (p shr 16 and 255) > 100
                assertFalse("ball on the clock at $x,$y", green)
            }
        }
    }

    // ---- switches -------------------------------------------------------------------

    private val none = LiveNotifs(emptyList(), emptyMap())

    private fun switch(key: String, on: Boolean) = keepPlaces(store, none, key) {
        if (key == Prefs.CLOCK_MODE) store.set(key, if (on) Prefs.CLOCK_TIME_DATE else Prefs.CLOCK_NONE)
        else store.set(key, on)
    }

    private fun all(): Map<AodItem, RectF> {
        ed.place()
        return AodItem.entries.mapNotNull { i -> ed.bounds(i)?.let { i to it } }.toMap()
    }

    private fun same(m: String, was: Map<AodItem, RectF>, now: Map<AodItem, RectF>, except: AodItem?) {
        for ((i, b) in was) {
            if (i == except) continue
            val n = now[i] ?: throw AssertionError("$m: $i is gone")
            near("$m: $i top", n.top, b.top, 1.1f * d)
            near("$m: $i x", n.centerX(), b.centerX(), 1.1f * d)
        }
    }

    /** The owner's report: without the clock the icons went up. */
    @Test
    fun switchingAnItemMovesNoOther() {
        val switches = mapOf(Prefs.CLOCK_MODE to AodItem.CLOCK, Prefs.CHARGE_ANIM to AodItem.BATTERY,
            Prefs.NOW_PLAYING to AodItem.SONG, Prefs.BATTERY_LIGHT to AodItem.DOT, Prefs.FP_SPOT to null,
            Prefs.NEXT_ALARM to AodItem.ALARM)
        for (anchor in listOf(Prefs.ICON_Y_CAMERA, Prefs.ICON_Y_TOP, Prefs.ICON_Y_BOTTOM))
        for (face in listOf(Prefs.FACE_CHUNKY, Prefs.FACE_TEXT))
        for (clockY in listOf(0, 262)) for (offset in listOf(20, 300)) for ((key, item) in switches) {
            fresh(anchor)
            store.set(Prefs.CLOCK_FACE, face)
            store.set(Prefs.CLOCK_Y_DP, clockY)
            store.set(Prefs.ICON_OFFSET_Y_DP, offset)
            val m = "$anchor $face $clockY $offset $key"
            val was = all()
            switch(key, false)
            assertTrue(m, store.trials.isEmpty())
            same("$m off", was, all(), item)
            switch(key, true)
            same("$m on again", was, all(), null)
        }
    }

    @Test
    fun theDateStaysWithoutTheTime() {
        for (clockY in listOf(0, 262)) {
            fresh()
            store.set(Prefs.CLOCK_Y_DP, clockY)
            val was = all()
            keepPlaces(store, none, Prefs.CLOCK_MODE) { store.set(Prefs.CLOCK_MODE, Prefs.CLOCK_DATE) }
            near("date", all()[AodItem.CLOCK]!!.bottom, was[AodItem.CLOCK]!!.bottom)
            same("date", was, all(), AodItem.CLOCK)
            keepPlaces(store, none, Prefs.CLOCK_MODE) { store.set(Prefs.CLOCK_MODE, Prefs.CLOCK_TIME_DATE) }
            same("time", was, all(), null)
        }
    }

    /** A clock that was never on finds a free place; the icons stay. */
    @Test
    fun aNewClockMakesNoIconMove() {
        for (face in listOf(Prefs.FACE_CHUNKY, Prefs.FACE_TEXT)) for (offset in listOf(0, 92, 300)) {
            fresh()
            store.prefs.edit().putString(Prefs.CLOCK_MODE, Prefs.CLOCK_NONE).putString(Prefs.CLOCK_FACE, face)
                .putInt(Prefs.CLOCK_Y_DP, 0).putInt(Prefs.ICON_OFFSET_Y_DP, offset).commit()
            val was = all()
            switch(Prefs.CLOCK_MODE, true)
            near("$face $offset", all()[AodItem.ICONS]!!.top, was[AodItem.ICONS]!!.top, 1.1f * d)
        }
    }

    @Test
    fun aDragOnTrialSurvivesASwitch() {
        moveTo(AodItem.ICONS, 300f, 560 * d)
        val was = all()
        val saved = store.prefs.getInt(Prefs.ICON_OFFSET_X_DP, 0)
        switch(Prefs.CLOCK_MODE, false)
        same("trial", was, all(), AodItem.CLOCK)
        assertTrue(store.trials.isNotEmpty())
        assertEquals(saved, store.prefs.getInt(Prefs.ICON_OFFSET_X_DP, 0))
    }

    @Test
    fun iconsOnlyMovesNothing() {
        for (offset in 0..400 step 25) {
            fresh()
            store.set(Prefs.ICON_OFFSET_Y_DP, offset)
            store.set(Prefs.CLOCK_Y_DP, 120)
            val was = all()
            store.set(Prefs.ICONS_ONLY, true)
            same("$offset", was.filterKeys { it == AodItem.ICONS || it == AodItem.DOT }, all(), null)
        }
    }

    // ---- the page itself -----------------------------------------------------------

    private fun compose(v: View): View? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) compose(v.getChildAt(i))?.let { return it }
        return null
    }

    @Test
    fun aFingerDragsAndConfirmSaves() {
        store.prefs.edit().putBoolean(Prefs.SIM_ICONS, true).commit()
        val a = Robolectric.buildActivity(
            MainActivity::class.java, Intent().putExtra(MainActivity.EXTRA_PAGE, "layout"),
        ).setup().get()
        val decor = a.window.decorView
        val root = compose(decor)!! as RootForTest
        fun idle() = shadowOf(a.mainLooper).idleFor(Duration.ofMillis(700))
        fun nodes(): List<SemanticsNode> { idle(); return root.semanticsOwner.getAllSemanticsNodes(true) }
        fun button(text: Int): SemanticsNode = nodes().first { n ->
            SemanticsActions.OnClick in n.config &&
                n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == a.getString(text) } == true
        }
        fun shot(name: String) {
            val dir = System.getenv("AOD_SHOTS") ?: return
            idle()
            val bmp = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
            decor.draw(Canvas(bmp))
            File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        fun swipe(x0: Float, y0: Float, x1: Float, y1: Float) {
            val t = SystemClock.uptimeMillis()
            fun send(action: Int, x: Float, y: Float, at: Long) {
                val e = MotionEvent.obtain(t, t + at, action, x, y, 0)
                e.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
                decor.dispatchTouchEvent(e)
                e.recycle()
                shadowOf(a.mainLooper).idleFor(Duration.ofMillis(16))
            }
            send(MotionEvent.ACTION_DOWN, x0, y0, 0)
            for (i in 1..10) send(MotionEvent.ACTION_MOVE, x0 + (x1 - x0) * i / 10, y0 + (y1 - y0) * i / 10, i * 16L)
            send(MotionEvent.ACTION_UP, x1, y1, 180)
        }
        shot("layout_start")
        // the preview: the only box with the proportions of the panel
        val preview = find(decor)!!
        val at = IntArray(2)
        preview.getLocationInWindow(at)
        val s = preview.width / ed.panel.x.toFloat()
        ed.live = LiveNotifs(emptyList(), emptyMap())
        ed.place()
        val song = b(AodItem.SONG)
        val x = at[0] + song.centerX() * s
        val y = at[1] + song.centerY() * s
        val saved = store.prefs.getInt(Prefs.NOW_PLAYING_Y, 900)
        swipe(x, y, x, y - 100 * d * s)
        shot("layout_dragged")
        assertEquals(saved, store.prefs.getInt(Prefs.NOW_PLAYING_Y, 900))
        val ok = button(R.string.ui_slider_confirm)
        assertFalse(SemanticsProperties.Disabled in ok.config)
        ok.config[SemanticsActions.OnClick].action!!.invoke()
        idle()
        shot("layout_saved")
        val now = store.prefs.getInt(Prefs.NOW_PLAYING_Y, 900)
        assertEquals(900 - 1000 * 100 * d / ed.panel.y, now.toFloat(), 8f)
        assertTrue(SemanticsProperties.Disabled in button(R.string.ui_slider_confirm).config)
    }

    /** The scaled renderer inside the preview's frame. */
    private fun find(v: View): View? {
        if (v is ViewGroup) for (i in 0 until v.childCount) {
            if (v.getChildAt(i) is GlowRendererView) return v
            find(v.getChildAt(i))?.let { return it }
        }
        return null
    }

    @Test
    fun itemsThatAreOffHaveNoFrame() {
        store.set(Prefs.NOW_PLAYING, false)
        store.set(Prefs.CHARGE_ANIM, false)
        store.set(Prefs.BATTERY_LIGHT, false)
        store.set(Prefs.NEXT_ALARM, false)
        ed.place()
        assertEquals(listOf(AodItem.CLOCK, AodItem.ICONS), AodItem.entries.filter { ed.bounds(it) != null })
        assertNotNull(ed.grabAt(Offset(b(AodItem.CLOCK).centerX(), b(AodItem.CLOCK).centerY()), null, 0.6f, d))
    }
}
