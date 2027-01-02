package com.zoffcc.applications.aod

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.setContent
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** The home page, on a screen tall enough to show all of it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "it-w411dp-h2200dp-night-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomePageTest {
    @After
    fun settleCompose() = shadowOf(android.os.Looper.getMainLooper()).idle()

    private fun compose(v: View): View? = when {
        v is RootForTest -> v
        v is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { compose(v.getChildAt(it)) }
        else -> null
    }

    /** The name changed; the id must not, or updates and settings are lost. */
    @Test
    fun theNewNameKeepsTheAppId() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("com.zoffcc.applications.aod", c.packageName)
        assertEquals("Owlways On", c.applicationInfo.loadLabel(c.packageManager).toString())
        assertEquals("Sempreacceso", c.getString(R.string.ui_subtitle))
        System.getenv("AOD_SHOTS")?.let { dir ->
            for ((name, id) in listOf("icon" to R.mipmap.ic_launcher, "tile" to R.drawable.ic_tile)) {
                val bmp = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888)
                val d = c.getDrawable(id)!!
                d.setBounds(0, 0, 432, 432)
                Canvas(bmp).apply { drawColor(0xFF607080.toInt()) }.let(d::draw)
                File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    @Test
    fun theGithubRowOpensTheProjectInTheBrowser() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        c.getSharedPreferences("update", Context.MODE_PRIVATE).edit().putString(
            "info",
            "{\"versionCode\":999999999,\"versionName\":\"1.1.5\",\"file\":\"aod-999999999.apk\",\"size\":10," +
                "\"sha256\":\"" + "ab".repeat(32) + "\",\"notes\":[\"one\",\"two\"]}",
        ).commit()
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(a.mainLooper).idleFor(Duration.ofMillis(700))
        val decor = a.window.decorView
        System.getenv("AOD_SHOTS")?.let { dir ->
            val bmp = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
            decor.draw(Canvas(bmp))
            File(dir, "home.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val row = (compose(decor)!! as RootForTest).semanticsOwner.getAllSemanticsNodes(true).first { n ->
            SemanticsActions.OnClick in n.config &&
                n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == a.getString(R.string.ui_github) } == true
        }
        while (shadowOf(a).nextStartedActivity != null) Unit
        row.config[SemanticsActions.OnClick].action!!.invoke()
        val i = shadowOf(a).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, i.action)
        assertEquals("https://github.com/samoggino/owlways-on", i.dataString)
    }

    /** A finger from y1 to y2, then 20 frames of rest. */
    private fun drag(a: MainActivity, y1: Float, y2: Float) {
        val t = android.os.SystemClock.uptimeMillis()
        for (i in 0..41) {
            val action = when (i) {
                0 -> MotionEvent.ACTION_DOWN
                21 -> MotionEvent.ACTION_UP
                else -> MotionEvent.ACTION_MOVE
            }
            if (i <= 21) {
                val e = MotionEvent.obtain(t, t + i * 16, action, 400f, y1 + (y2 - y1) * minOf(i, 20) / 20, 0)
                a.window.decorView.dispatchTouchEvent(e)
                e.recycle()
            }
            shadowOf(a.mainLooper).idleFor(Duration.ofMillis(16))
        }
    }

    @Test
    @Config(qualifiers = "it-w411dp-h800dp-night-420dpi")
    fun pullingDownLooksForAnUpdateAndScrollingDoesNot() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        var checks = 0
        val actions = object : UiActions by a {
            override fun refreshUpdate() {
                checks++
            }
        }
        a.setContent {
            AodTheme {
                AodApp(PrefStore(a), Perms(true, true, true, true), emptyList(), LiveNotifs(emptyList(), emptyMap()), "", actions)
            }
        }
        shadowOf(a.mainLooper).idleFor(Duration.ofMillis(700))
        drag(a, 1500f, 700f)
        // only back to the top: the title opens, no check
        drag(a, 600f, 1500f)
        assertEquals(0, checks)
        drag(a, 600f, 2000f)
        assertEquals(1, checks)
    }
}
