package com.zoffcc.applications.aod

/**
 * The two always-on modes: icons over the phone's own AOD, or AoD's black
 * screen. Each keeps its own clock choice and icon height, because a height
 * that suits one puts the icons on top of the clock in the other.
 */
object AodModes {
    // internal, so neither in SettingsSchema nor in the settings export
    private const val SAVED_CLOCK = "_saved_clock"
    private const val SAVED_ANCHOR = "_saved_anchor"
    private const val SAVED_OFFSET = "_saved_offset"

    class Place(val clockMode: String, val anchor: String, val offsetYDp: Int)

    private fun prefix(stock: Boolean) = if (stock) "mode_stock" else "mode_black"

    private fun current(store: PrefStore) = Place(
        store.string(Prefs.CLOCK_MODE), store.string(Prefs.ICON_Y_ANCHOR), store.int(Prefs.ICON_OFFSET_Y_DP),
    )

    /** What the given mode shows now, or would show once selected. */
    fun place(store: PrefStore, stock: Boolean): Place {
        val now = current(store)
        if (store.bool(Prefs.SHOW_STOCK_AOD) == stock) return now
        val p = prefix(stock)
        if (store.prefs.contains(p + SAVED_OFFSET)) {
            return Place(
                store.prefs.getString(p + SAVED_CLOCK, null) ?: Prefs.CLOCK_NONE,
                store.prefs.getString(p + SAVED_ANCHOR, null) ?: now.anchor,
                store.prefs.getInt(p + SAVED_OFFSET, now.offsetYDp),
            )
        }
        if (!stock) return now
        // The offset marks the top of the clock. Without AoD's clock the icons
        // would jump up there, onto the phone's: keep them where they are,
        // which is below the fingerprint symbol if they would cover it.
        if (now.anchor == Prefs.ICON_Y_BOTTOM) return Place(Prefs.CLOCK_NONE, now.anchor, now.offsetYDp)
        val density = store.context.resources.displayMetrics.density
        val panelH = CutoutLocator.realSize(store.context).y / density
        // where the anchors start, as in GlowRendererView
        val base = if (now.anchor == Prefs.ICON_Y_TOP) 0f
        else maxOf(CutoutLocator.cameraRect(store.context).bottom / density + 22f, panelH * 0.10f)
        val top = base + now.offsetYDp + clockAboveDp(store, now.clockMode)
        val rowH = store.int(Prefs.ICON_SIZE_DP) +
            if (store.bool(Prefs.ICON_COUNT)) store.int(Prefs.ICON_COUNT_SIZE_DP) + 4f else 0f
        val spot = panelH * store.int(Prefs.FP_SPOT_Y) / 1000f
        val half = GlowRendererView.FP_SIZE_DP / 2f + GlowRendererView.FP_GAP_DP
        val clear = IconMath.clearOf(top, rowH, spot - half, spot + half, top, panelH - 16f)
        val free = if (clear.isNaN()) top else clear
        return Place(Prefs.CLOCK_NONE, now.anchor, Math.round(free - base).coerceAtMost(800))
    }

    fun select(store: PrefStore, stock: Boolean) {
        if (store.bool(Prefs.SHOW_STOCK_AOD) == stock) return
        val old = current(store)
        val new = place(store, stock)
        val p = prefix(!stock)
        val ed = store.prefs.edit()
            .putString(p + SAVED_CLOCK, old.clockMode)
            .putString(p + SAVED_ANCHOR, old.anchor)
            .putInt(p + SAVED_OFFSET, old.offsetYDp)
            .putString(Prefs.CLOCK_MODE, new.clockMode)
            .putString(Prefs.ICON_Y_ANCHOR, new.anchor)
            .putInt(Prefs.ICON_OFFSET_Y_DP, new.offsetYDp)
            .putBoolean(Prefs.SHOW_STOCK_AOD, stock)
        if (stock) {
            // the phone draws its own screen: black canvases would cover it
            ed.putBoolean(Prefs.CANVAS_FALLBACK, false).putBoolean(Prefs.AWAKE_PANEL, false)
        }
        ed.apply()
        store.trials.remove(Prefs.ICON_OFFSET_Y_DP)     // it was meant for the other mode
    }

    /** How far AoD's clock reaches above the icons, in dp. */
    fun clockAboveDp(store: PrefStore, clockMode: String): Float {
        val timeH = if (ClockFace.isFace(store.string(Prefs.CLOCK_FACE))) {
            store.int(Prefs.CLOCK_FACE_SIZE_DP).toFloat()
        } else {
            store.int(Prefs.CLOCK_TIME_SIZE_DP) * 1.2f
        }
        return ClockMath.aboveIconsH(
            ClockMath.showTime(clockMode), store.int(Prefs.CLOCK_TIME_OFFSET_DP).toFloat(), timeH,
            ClockMath.showDate(clockMode), store.int(Prefs.CLOCK_DATE_OFFSET_DP).toFloat(),
            store.int(Prefs.CLOCK_DATE_SIZE_DP) * 1.2f,
        )
    }

    /** Forgets both, e.g. when a settings file replaces everything. */
    @JvmStatic
    fun forget(ed: android.content.SharedPreferences.Editor) {
        for (stock in listOf(true, false)) {
            for (k in listOf(SAVED_CLOCK, SAVED_ANCHOR, SAVED_OFFSET)) ed.remove(prefix(stock) + k)
        }
    }
}
