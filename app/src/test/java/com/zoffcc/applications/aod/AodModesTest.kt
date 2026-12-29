package com.zoffcc.applications.aod

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The two modes keep their own clock and icon height; the miniatures show them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h923dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AodModesTest {
    private lateinit var store: PrefStore

    @Before
    fun setUp() {
        // what stays without notifications needs exact alarms
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        store = PrefStore(ApplicationProvider.getApplicationContext())
        store.prefs.edit().clear().commit()
        // the "Match the Pixel clock" layout: digits from 262 to 537 dp
        store.set(Prefs.CLOCK_MODE, Prefs.CLOCK_TIME)
        store.set(Prefs.CLOCK_FACE, Prefs.FACE_CHUNKY)
        store.set(Prefs.CLOCK_FACE_SIZE_DP, 275)
        store.set(Prefs.CLOCK_TIME_OFFSET_DP, 61)
        store.set(Prefs.ICON_Y_ANCHOR, Prefs.ICON_Y_TOP)
        store.set(Prefs.ICON_OFFSET_Y_DP, 262)
        store.set(Prefs.AOD_VISIBILITY, 50)
    }

    @Test
    fun iconsStayBelowTheClockInStockMode() {
        // 598 is where they are, but the fingerprint symbol is there
        store.set(Prefs.ICON_SIZE_DP, 64)
        assertEquals(701, AodModes.place(store, true).offsetYDp)
        store.set(Prefs.ICON_SIZE_DP, 24)
        store.set(Prefs.ICON_COUNT, false)
        assertEquals(598, AodModes.place(store, true).offsetYDp)
        AodModes.select(store, true)
        assertTrue(store.bool(Prefs.SHOW_STOCK_AOD))
        assertEquals(598, store.int(Prefs.ICON_OFFSET_Y_DP))
        assertEquals(Prefs.CLOCK_NONE, store.string(Prefs.CLOCK_MODE))
    }

    @Test
    fun eachModeKeepsItsOwnPlace() {
        AodModes.select(store, true)
        store.set(Prefs.ICON_OFFSET_Y_DP, 400)
        AodModes.select(store, false)
        assertEquals(262, store.int(Prefs.ICON_OFFSET_Y_DP))
        assertEquals(Prefs.CLOCK_TIME, store.string(Prefs.CLOCK_MODE))
        AodModes.select(store, true)
        assertEquals(400, store.int(Prefs.ICON_OFFSET_Y_DP))
    }

    @Test
    fun bottomAnchorIsNotMovedByTheClock() {
        store.set(Prefs.ICON_Y_ANCHOR, Prefs.ICON_Y_BOTTOM)
        assertEquals(262, AodModes.place(store, true).offsetYDp)
    }

    /** A clock dimmer than 100% was cut off where it stood before its offset. */
    @Test
    fun dimmedClockIsNotCutOff() {
        store.set(Prefs.CLOCK_ALWAYS, true)
        val b = render()
        val dp = b.width / 411f
        var top = -1
        var bottom = -1
        for (y in (240 * dp).toInt() until (560 * dp).toInt()) {
            val lit = (b.width / 4 until b.width * 3 / 4).any { b.getPixel(it, y) and 0xFF > 40 }
            if (lit) {
                if (top < 0) top = y
                bottom = y
            }
        }
        assertEquals(262f, top / dp, 6f)
        assertEquals(537f, bottom / dp, 6f)
    }

    /** The miniature shows the overlay's own drawing, the symbol included. */
    @Test
    fun previewShowsTheFingerprintSymbol() {
        store.set(Prefs.CLOCK_MODE, Prefs.CLOCK_NONE)
        assertTrue(litAtSensor(render()))
        store.set(Prefs.FP_SPOT, false)
        assertFalse(litAtSensor(render()))
    }

    /** One switch leaves only the icons, where they were, in both modes. */
    @Test
    fun iconsOnlyHidesClockAndFingerprint() {
        store.set(Prefs.CLOCK_ALWAYS, true)
        store.set(Prefs.ICON_SIZE_DP, 24)
        store.set(Prefs.ICON_COUNT, false)
        store.set(Prefs.SIM_ICONS, true)
        val pm = org.robolectric.Shadows.shadowOf(store.context.packageManager)
        val whatsapp = android.content.ComponentName("com.whatsapp", "Main")
        pm.addActivityIfNotPresent(whatsapp)
        pm.addIntentFilterForActivity(whatsapp, android.content.IntentFilter(android.content.Intent.ACTION_MAIN).apply {
            addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        })
        for (stock in listOf(false, true)) {
            AodModes.select(store, stock)
            store.set(Prefs.ICONS_ONLY, false)
            val before = render()
            assertTrue(litAtSensor(before))
            assertTrue(litRows(before, 100, 560))
            store.set(Prefs.ICONS_ONLY, true)
            val after = render()
            assertFalse(litAtSensor(after))
            assertFalse(litRows(after, 30, 590))
            assertTrue(litRows(after, 598, 622))     // the icons did not move
            assertFalse(litRows(after, 630, 915))
        }
        // what it hides is only hidden
        assertTrue(store.bool(Prefs.SHOW_STOCK_AOD))
        AodModes.select(store, false)
        assertEquals(Prefs.CLOCK_TIME, store.string(Prefs.CLOCK_MODE))
        assertTrue(store.bool(Prefs.FP_SPOT))
    }

    /** Anything drawn between these heights of the panel, in dp. */
    private fun litRows(b: Bitmap, from: Int, to: Int): Boolean {
        val dp = b.height / 923f
        return ((from * dp).toInt() until (to * dp).toInt()).any { y ->
            (b.width / 8 until b.width * 7 / 8).any { b.getPixel(it, y) and 0xFFFFFF != 0 }
        }
    }

    private fun litAtSensor(b: Bitmap): Boolean {
        val cy = (b.height * 0.73f).toInt()
        return (cy - 15..cy + 15).any { y ->
            (b.width / 2 - 15..b.width / 2 + 15).any { b.getPixel(it, y) and 0xFF > 40 }
        }
    }

    private fun render(): Bitmap {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        a.setContent { Box(Modifier.width(206.dp)) { PhonePreview(store) } }
        shadowOf(a.mainLooper).idleFor(java.time.Duration.ofSeconds(1))   // past the fade-in
        val content = a.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
        val w = (206 * a.resources.displayMetrics.density).toInt()
        val b = Bitmap.createBitmap(w, w * 923 / 411, Bitmap.Config.ARGB_8888)
        content.draw(Canvas(b))
        return b
    }
}
