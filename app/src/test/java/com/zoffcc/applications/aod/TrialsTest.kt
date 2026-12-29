package com.zoffcc.applications.aod

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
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

/** A slider only tries its value out: its own button saves it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h923dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TrialsTest {
    private lateinit var store: PrefStore

    @Before
    fun setUp() {
        store = PrefStore(ApplicationProvider.getApplicationContext())
        store.prefs.edit().clear().commit()
    }

    @Test
    fun onlyThePreviewSeesATrial() {
        store.tryOut(Prefs.ICON_GAP_DP, 40)
        assertEquals(12, Prefs.iconGapDp(store.context))
        assertEquals(40, Prefs.iconGapDp(store.shown.context))
        assertEquals(40, store.shown.int(Prefs.ICON_GAP_DP))
        store.confirm(Prefs.ICON_GAP_DP)
        assertEquals(40, Prefs.iconGapDp(store.context))
        assertTrue(store.trials.isEmpty())
    }

    @Test
    fun confirmingOneLeavesTheOthersOnTrial() {
        store.tryOut(Prefs.ICON_GAP_DP, 40)
        store.tryOut(Prefs.ICON_ROW_GAP_DP, 50)
        store.confirm(Prefs.ICON_GAP_DP)
        assertEquals(12, Prefs.iconRowGapDp(store.context))
        assertEquals(setOf(Prefs.ICON_ROW_GAP_DP), store.trials.keys.toSet())
    }

    @Test
    fun theSavedValueIsNoTrialAndASavedOneWins() {
        store.tryOut(Prefs.ICON_GAP_DP, 40)
        store.tryOut(Prefs.ICON_GAP_DP, 12)
        assertTrue(store.trials.isEmpty())
        store.tryOut(Prefs.ICON_GAP_DP, 40)
        store.set(Prefs.ICON_GAP_DP, 8)
        assertEquals(8, store.shown.int(Prefs.ICON_GAP_DP))
    }

    /** Prefs.clockYDp saves a height once it sees the Pixel clock's sizes. */
    @Test
    fun drawingATrialSavesNothing() {
        store.set(Prefs.CLOCK_FACE, Prefs.FACE_CHUNKY)
        store.set(Prefs.CLOCK_FACE_SIZE_DP, 275)
        store.set(Prefs.CLOCK_FACE_WIDTH, 30)
        store.tryOut(Prefs.CLOCK_TIME_OFFSET_DP, 61)
        Prefs.clockYDp(store.shown.context)
        assertFalse(store.prefs.contains(Prefs.CLOCK_Y_DP))
    }

    @Test
    fun theButtonsOfASlider() {
        store.set(Prefs.ICON_OFFSET_X_DP, 30)
        val a = Robolectric.buildActivity(
            MainActivity::class.java, Intent().putExtra(MainActivity.EXTRA_PAGE, "position"),
        ).setup().get()
        val root = compose(a.window.decorView)!!
        fun nodes(): List<SemanticsNode> {
            shadowOf(a.mainLooper).idleFor(java.time.Duration.ofSeconds(1))
            return root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
                .sortedBy { it.positionInRoot.y }
        }
        fun button(text: Int): SemanticsNode = nodes().first { n ->
            n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == a.getString(text) } == true
        }
        fun enabled(text: Int) = SemanticsProperties.Disabled !in button(text).config
        fun click(text: Int) = button(text).config[SemanticsActions.OnClick].action!!.invoke()

        // the first slider of the page: the sideways shift
        assertFalse(enabled(R.string.ui_slider_confirm))
        nodes().first { SemanticsActions.SetProgress in it.config }
            .config[SemanticsActions.SetProgress].action!!.invoke(300f)
        assertTrue(enabled(R.string.ui_slider_confirm))
        assertEquals(30, Prefs.iconOffsetXDp(a))
        click(R.string.ui_slider_confirm)
        assertEquals(100, Prefs.iconOffsetXDp(a))
        assertFalse(enabled(R.string.ui_slider_confirm))

        click(R.string.ui_slider_reset)
        assertFalse(enabled(R.string.ui_slider_reset))
        assertEquals(100, Prefs.iconOffsetXDp(a))
        click(R.string.ui_slider_confirm)
        assertEquals(0, Prefs.iconOffsetXDp(a))
    }

    private fun compose(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) compose(v.getChildAt(i))?.let { return it }
        return null
    }
}
