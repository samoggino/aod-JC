package com.zoffcc.applications.aod

import java.util.Date
import java.text.DateFormat
import android.provider.Settings
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale

enum class Page { HOME, LAYOUT, STYLE, ICONS, POSITION, CLOCK, WHEN, APPS, BATTERY, RING, BACKUP, ADVANCED }

/** What the permission card shows. */
data class Perms(val listener: Boolean, val access: Boolean, val battery: Boolean, val canAuto: Boolean)

/** Everything the screens ask the activity to do. */
interface UiActions {
    fun openNotificationAccess()
    fun openAccessibility()
    fun requestBattery()
    fun autoEnable()
    fun checkUpdate()
    fun refreshUpdate()
    fun installUpdate()
    fun openGithub()
    fun testLight()
    fun hideLight()
    fun addIconsTile()
    fun pickApps(persistent: Boolean)
    fun exportSettings(otherFolder: Boolean)
    fun importSettings()
    fun detectCutout()
    fun resetPosition()
    fun setAppColor(pkg: String, color: Int)
}

private class Category(val page: Page, val icon: ImageVector, val title: Int, val summary: Int)

private val CATEGORIES = listOf(
    Category(Page.LAYOUT, Icons.Outlined.DragIndicator, R.string.ui_cat_layout, R.string.ui_cat_layout_sum),
    Category(Page.STYLE, Icons.Outlined.Palette, R.string.ui_cat_style, R.string.ui_cat_style_sum),
    Category(Page.ICONS, Icons.Outlined.Apps, R.string.ui_cat_icons, R.string.ui_cat_icons_sum),
    Category(Page.POSITION, Icons.Outlined.OpenWith, R.string.ui_cat_position, R.string.ui_cat_position_sum),
    Category(Page.CLOCK, Icons.Outlined.Schedule, R.string.ui_cat_clock, R.string.ui_cat_clock_sum),
    Category(Page.WHEN, Icons.Outlined.NotificationsActive, R.string.ui_cat_when, R.string.ui_cat_when_sum),
    Category(Page.APPS, Icons.Outlined.FilterList, R.string.ui_cat_apps, R.string.ui_cat_apps_sum),
    Category(Page.BATTERY, Icons.Outlined.BatteryChargingFull, R.string.ui_cat_battery, R.string.ui_cat_battery_sum),
    Category(Page.RING, Icons.Outlined.PhotoCamera, R.string.ui_cat_ring, R.string.ui_cat_ring_sum),
    Category(Page.BACKUP, Icons.Outlined.Backup, R.string.ui_cat_backup, R.string.ui_cat_backup_sum),
    Category(Page.ADVANCED, Icons.Outlined.Tune, R.string.ui_cat_advanced, R.string.ui_cat_advanced_sum),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AodApp(
    store: PrefStore,
    perms: Perms,
    items: List<String>,
    live: LiveNotifs,
    log: String,
    actions: UiActions,
    startPage: Page = Page.HOME,
) {
    var pageName by rememberSaveable { mutableStateOf(startPage.name) }
    val page = Page.valueOf(pageName)
    // the setting a search result pointed at, highlighted on its page
    var highlight by rememberSaveable { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    fun go(p: Page, text: String? = null) {
        if (store.trials.isNotEmpty()) {
            store.trials.clear()
            android.widget.Toast.makeText(ctx, R.string.ui_trial_dropped, android.widget.Toast.LENGTH_SHORT).show()
        }
        highlight = text
        pageName = p.name
    }
    BackHandler(enabled = page != Page.HOME) { go(Page.HOME) }
    androidx.compose.runtime.CompositionLocalProvider(LocalNotifs provides live) {

    AnimatedContent(
        targetState = page,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "page",
    ) { p ->
        if (p == Page.HOME) {
            HomeScreen(store, perms, items, actions,
                openHit = { pg, text -> go(pg, text) },
            ) { go(it) }
        } else {
            val cat = CATEGORIES.first { it.page == p }
            SubScreen(stringResource(cat.title), onBack = { go(Page.HOME) }) {
                androidx.compose.runtime.CompositionLocalProvider(LocalHighlight provides highlight) {
                when (p) {
                    Page.LAYOUT -> LayoutPage(store)
                    Page.STYLE -> StylePage(store)
                    Page.ICONS -> IconsPage(store)
                    Page.POSITION -> PositionPage(store, actions)
                    Page.CLOCK -> ClockPage(store)
                    Page.WHEN -> WhenPage(store)
                    Page.APPS -> AppsPage(store, actions)
                    Page.BATTERY -> BatteryPage(store)
                    Page.RING -> RingPage(store, actions)
                    Page.BACKUP -> BackupPage(actions)
                    Page.ADVANCED -> AdvancedPage(store, log)
                    Page.HOME -> Unit
                }
                }
            }
        }
    }
    }
}

// ---- scaffolds -----------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubScreen(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back))
                    }
                },
                scrollBehavior = scroll,
            )
        },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(pad)
                .padding(bottom = 24.dp),
        ) { content() }
    }
}

// ---- home ----------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    store: PrefStore,
    perms: Perms,
    items: List<String>,
    actions: UiActions,
    openHit: (Page, String) -> Unit,
    open: (Page) -> Unit,
) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var query by rememberSaveable { mutableStateOf("") }
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.app_name))
                        Text(
                            stringResource(R.string.ui_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                scrollBehavior = scroll,
            )
        },
    ) { pad ->
        // Pulling down first brings the title back, then looks for an update.
        val pull = rememberPullToRefreshState()
        val titleOpen by remember { derivedStateOf { scroll.state.collapsedFraction == 0f } }
        Box(
            Modifier.pullToRefresh(
                isRefreshing = Updater.refreshing,
                state = pull,
                enabled = titleOpen && Updater.step == Updater.Step.IDLE,
                onRefresh = actions::refreshUpdate,
            ),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(pad)
                    .padding(bottom = 24.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    placeholder = { Text(stringResource(R.string.ui_search)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Outlined.Close, stringResource(R.string.ui_clear_search))
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
                if (query.isNotBlank()) {
                    SearchResults(query, store.bool(Prefs.SHOW_STOCK_AOD), openHit)
                } else {
                UpdateCard(actions)
                SetupCard(perms, actions)
                MasterCard(store)
                ModeCard(store, actions)
                NowCard(store, items, actions)
                SectionLabel(stringResource(R.string.ui_settings))
                SettingsGroup(null) {
                    val stock = store.bool(Prefs.SHOW_STOCK_AOD)
                    CATEGORIES.forEachIndexed { i, c ->
                        if (i > 0) RowDivider()
                        val off = stock && c.page == Page.CLOCK
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable(enabled = !off) { open(c.page) },
                            leadingContent = {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(c.icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                    }
                                }
                            },
                            headlineContent = { Text(stringResource(c.title)) },
                            supportingContent = {
                                Text(stringResource(if (off) R.string.ui_not_with_stock else c.summary))
                            },
                            trailingContent = {
                                if (!off) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                            },
                        )
                    }
                }
                SettingsGroup(stringResource(R.string.ui_about)) {
                    if (Updater.info == null) {
                        ActionRow(
                            title = stringResource(R.string.ui_upd_check),
                            summary = if (Updater.step == Updater.Step.CHECKING) stringResource(R.string.ui_upd_checking)
                            else Updater.message ?: stringResource(R.string.ui_upd_check_sum),
                            enabled = Updater.step == Updater.Step.IDLE,
                            onClick = actions::checkUpdate,
                        )
                        RowDivider()
                    }
                    ActionRow(
                        title = stringResource(R.string.ui_github),
                        summary = PROJECT_URL.removePrefix("https://"),
                        trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                        onClick = actions::openGithub,
                    )
                }
                SmallCaption(
                    stringResource(R.string.ui_footer, BuildConfig.VERSION_NAME + "." + BuildConfig.VERSION_CODE, BuildConfig.GitHash),
                    Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                )
                }
            }
            PullToRefreshDefaults.Indicator(
                state = pull,
                isRefreshing = Updater.refreshing,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = pad.calculateTopPadding()),
            )
        }
    }
}

/** Opened in the browser: the app itself does not connect to it. */
internal const val PROJECT_URL = "https://github.com/samoggino/owlways-on"

/**
 * On top of the home page, only while there is a new version. Not in the
 * tertiary color: with some wallpapers that is a strong red, like an error.
 */
@Composable
private fun UpdateCard(actions: UiActions) {
    val new = Updater.info ?: return
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
            Text(
                stringResource(R.string.ui_upd_new, new.versionName + "." + new.versionCode),
                style = MaterialTheme.typography.titleMedium,
            )
            if (new.notes.isNotEmpty()) {
                Text(new.notes, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
            }
            val busy = when (Updater.step) {
                Updater.Step.DOWNLOADING -> stringResource(R.string.ui_upd_downloading, Updater.percent)
                Updater.Step.INSTALLING -> stringResource(R.string.ui_upd_installing)
                else -> null
            }
            Text(
                busy ?: Updater.message ?: stringResource(R.string.ui_upd_reopen),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp),
            )
            Button(
                onClick = actions::installUpdate,
                enabled = Updater.step == Updater.Step.IDLE,
                modifier = Modifier.align(Alignment.End).padding(top = 8.dp),
            ) { Text(stringResource(R.string.ui_upd_install)) }
        }
    }
}

@Composable
private fun SetupCard(perms: Perms, actions: UiActions) {
    val ready = perms.listener && perms.access && perms.battery
    val colors = if (ready) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    else CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = colors,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        if (ready) {
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.CheckCircle, null) },
                headlineContent = { Text(stringResource(R.string.ui_setup_ready)) },
                supportingContent = { Text(stringResource(R.string.ui_setup_ready_sum)) },
            )
        } else Column(Modifier.padding(vertical = 8.dp)) {
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.Warning, null) },
                headlineContent = {
                    Text(stringResource(R.string.ui_setup_title), style = MaterialTheme.typography.titleMedium)
                },
                supportingContent = { Text(stringResource(R.string.ui_setup_sum)) },
            )
            PermRow(Icons.Outlined.Notifications, R.string.ui_perm_notif, R.string.ui_perm_notif_sum,
                true, perms.listener, actions::openNotificationAccess)
            PermRow(Icons.Outlined.Accessibility, R.string.ui_perm_access, R.string.ui_perm_access_sum,
                true, perms.access, actions::openAccessibility)
            if (!perms.access && perms.canAuto) {
                TextButton(onClick = actions::autoEnable, modifier = Modifier.padding(start = 56.dp)) {
                    Text(stringResource(R.string.ui_perm_auto))
                }
            }
            PermRow(Icons.Outlined.BatteryChargingFull, R.string.ui_perm_battery, R.string.ui_perm_battery_sum,
                false, perms.battery, actions::requestBattery)
        }
    }
}

@Composable
private fun PermRow(icon: ImageVector, title: Int, summary: Int, required: Boolean, ok: Boolean, onClick: () -> Unit) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(if (ok) Icons.Outlined.CheckCircle else icon, null) },
        overlineContent = {
            Text(stringResource(if (required) R.string.ui_perm_required else R.string.ui_perm_recommended))
        },
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(stringResource(summary)) },
        trailingContent = {
            if (!ok) {
                Button(onClick = onClick) { Text(stringResource(R.string.ui_perm_enable)) }
            }
        },
    )
}

@Composable
private fun MasterCard(store: PrefStore) {
    val on = store.bool(Prefs.ENABLED)
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (on) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHighest,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            Modifier
                .selectable(selected = on, role = Role.Switch) { store.set(Prefs.ENABLED, !on) }
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (on) R.string.ui_master_on else R.string.ui_master_off),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(stringResource(R.string.ui_master_sum), style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.width(16.dp))
            Switch(checked = on, onCheckedChange = null)
        }
    }
}

/** The headline choice: keep the phone's own AOD visible, or cover it. */
@Composable
private fun ModeCard(store: PrefStore, actions: UiActions) {
    val stock = store.bool(Prefs.SHOW_STOCK_AOD)
    SettingsGroup(stringResource(R.string.ui_mode_title)) {
        PrefSwitch(
            store, Prefs.ICONS_ONLY,
            stringResource(R.string.ui_icons_only),
            stringResource(R.string.ui_icons_only_sum),
            icon = Icons.Outlined.VisibilityOff,
        )
        if (android.os.Build.VERSION.SDK_INT >= 33 && !store.bool(Prefs.ICONS_TILE)) {
            FilledTonalButton(
                onClick = actions::addIconsTile,
                modifier = Modifier.padding(start = 56.dp, bottom = 12.dp),
            ) { Text(stringResource(R.string.ui_icons_only_tile)) }
        }
        RowDivider()
        Row(
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max)   // both cards as tall as the taller one
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ModeOption(
                store, stockMode = true, selected = stock,
                title = stringResource(R.string.ui_mode_stock),
                summary = stringResource(R.string.ui_mode_stock_sum),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            ModeOption(
                store, stockMode = false, selected = !stock,
                title = stringResource(R.string.ui_mode_black),
                summary = stringResource(R.string.ui_mode_black_sum),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        if (stock) {
            RowDivider()
            IntPrefSlider(
                store, Prefs.ICON_OFFSET_Y_DP, minOf(0, store.int(Prefs.ICON_OFFSET_Y_DP)), maxOf(800, store.int(Prefs.ICON_OFFSET_Y_DP)),
                label = { stringResource(R.string.ui_mode_offset, it) },
                summary = stringResource(R.string.ui_mode_offset_sum),
                sketch = iconsSketch(store),
            )
            if (!PixelLook.applied(store)) {
                FixRow(
                    stringResource(R.string.ui_pixel_look),
                    stringResource(R.string.ui_pixel_look_fix),
                    Icons.Outlined.AutoAwesome,
                ) { PixelLook.apply(store) }
            }
            RowDivider()
            PrefSwitch(
                store, Prefs.STAY_ON_TOP,
                stringResource(R.string.ui_stay_on_top),
                stringResource(R.string.ui_stay_on_top_sum),
            )
            if (store.string(Prefs.STYLE) != Prefs.STYLE_ICONS) {
                FixRow(stringResource(R.string.ui_warn_style), stringResource(R.string.ui_warn_style_fix)) {
                    store.set(Prefs.STYLE, Prefs.STYLE_ICONS)
                }
            }
            if (store.string(Prefs.CLOCK_MODE) != Prefs.CLOCK_NONE && !store.bool(Prefs.ICONS_ONLY)) {
                FixRow(stringResource(R.string.ui_warn_two_clocks), stringResource(R.string.ui_warn_two_clocks_fix)) {
                    store.set(Prefs.CLOCK_MODE, Prefs.CLOCK_NONE)
                }
            }
        }
    }
}

/**
 * Icon look that sits naturally under the Pixel's own AOD clock: small,
 * tight, centred, no plates or badges. Only size and spacing are touched;
 * position (the offset slider above) and colors stay the user's.
 */
private object PixelLook {
    private val ints = listOf(
        Prefs.ICON_SIZE_DP to 24,
        Prefs.ICON_GAP_DP to 8,
        Prefs.ICON_ROW_GAP_DP to 8,
        Prefs.ICON_OFFSET_X_DP to 0,
        Prefs.ICON_PER_ROW to 0,
        Prefs.ICON_COUNT_SIZE_DP to 11,
    )
    private val bools = listOf(
        Prefs.ICON_PLATE to false,
        Prefs.ICON_CENTER_H to true,
        Prefs.ICON_LAST_ROW_CENTER to true,
        Prefs.ICON_COUNT_BADGE to false,
    )

    fun applied(store: PrefStore) =
        ints.all { (k, v) -> store.int(k) == v } && bools.all { (k, v) -> store.bool(k) == v }

    fun apply(store: PrefStore) {
        ints.forEach { (k, v) -> store.set(k, v) }
        bools.forEach { (k, v) -> store.set(k, v) }
    }
}

/**
 * The large clock of the Pixel lock screen, measured on a Pixel 9 screenshot
 * (1080x2424, 420 dpi): digits 275 dp tall in all, starting 262 dp from the
 * top, the date centered 40 dp below them. The icons follow under the date.
 */
private object PixelClock {
    private val ints = listOf(
        Prefs.CLOCK_FACE_SIZE_DP to 275,
        Prefs.CLOCK_FACE_WIDTH to 30,
        Prefs.CLOCK_TIME_OFFSET_DP to 61,
        Prefs.CLOCK_DATE_OFFSET_DP to 12,
        Prefs.CLOCK_DATE_SIZE_DP to 16,
        Prefs.CLOCK_Y_DP to Prefs.PIXEL_CLOCK_Y_DP,
    )
    private val strings = listOf(
        Prefs.CLOCK_TIME_ALIGN to "center",
        Prefs.CLOCK_DATE_ALIGN to "center",
        Prefs.CLOCK_DATE_FONT to "medium",
    )

    fun applied(store: PrefStore) = store.bool(Prefs.BLACKOUT_FULL) &&
        ints.all { (k, v) -> store.int(k) == v } && strings.all { (k, v) -> store.string(k) == v }

    fun apply(store: PrefStore) {
        ints.forEach { (k, v) -> store.set(k, v) }
        strings.forEach { (k, v) -> store.set(k, v) }
        // the icons sit in the lower third, which a partial field leaves out
        store.set(Prefs.BLACKOUT_FULL, true)
    }
}

@Composable
internal fun FixRow(
    text: String,
    fix: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Outlined.Warning,
    onFix: () -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        NoteRow(text, icon)
        FilledTonalButton(onClick = onFix, modifier = Modifier.padding(start = 32.dp)) { Text(fix) }
    }
}

/** On pages whose settings "icons only" leaves without effect. */
@Composable
internal fun IconsOnlyNote(store: PrefStore) {
    if (!store.bool(Prefs.ICONS_ONLY)) return
    FixRow(stringResource(R.string.ui_icons_only_note), stringResource(R.string.ui_icons_only_off)) {
        store.set(Prefs.ICONS_ONLY, false)
    }
}

@Composable
private fun ModeOption(
    store: PrefStore,
    stockMode: Boolean,
    selected: Boolean,
    title: String,
    summary: String,
    modifier: Modifier,
) {
    val border = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .border(if (selected) 2.dp else 1.dp, border, RoundedCornerShape(20.dp))
            .selectable(selected = selected, role = Role.RadioButton) {
                AodModes.select(store, stockMode)
            }
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // fixed size: the cards measure their height before the miniature does
        Box(Modifier.size(128.dp, 128.dp / panelRatio(LocalContext.current))) {
            PhonePreview(store, Modifier.fillMaxWidth(), stockAod = stockMode)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null)
            Spacer(Modifier.width(6.dp))
            Text(title, style = MaterialTheme.typography.titleSmall)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            summary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NowCard(store: PrefStore, items: List<String>, actions: UiActions) {
    val ctx = LocalContext.current
    var colorFor by rememberSaveable { mutableStateOf<String?>(null) }
    SettingsGroup(stringResource(R.string.ui_now_title)) {
        if (items.isEmpty()) {
            NoteRow(stringResource(R.string.ui_now_empty), Icons.Outlined.Notifications)
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for (pkg in items.distinct()) {
                    val override = store.let { it.tick; Prefs.appColor(ctx, pkg) }
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .combinedClickable(onClick = {}, onLongClick = { colorFor = pkg })
                            .then(
                                if (override != android.graphics.Color.TRANSPARENT)
                                    Modifier.border(3.dp, Color(override), CircleShape) else Modifier,
                            )
                            .padding(4.dp),
                    ) {
                        AppIcon(pkg, 44.dp)
                    }
                }
            }
            SmallCaption(stringResource(R.string.ui_now_hint), Modifier.padding(horizontal = 16.dp))
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(onClick = actions::testLight, modifier = Modifier.weight(1f)) {
                Icon(Icons.Outlined.PlayArrow, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ui_test))
            }
            OutlinedButton(onClick = actions::hideLight, modifier = Modifier.weight(1f)) {
                Icon(Icons.Outlined.VisibilityOff, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ui_hide))
            }
        }
        SwitchRow(
            stringResource(R.string.ui_sim),
            stringResource(R.string.ui_sim_sum),
            checked = store.let { it.tick; Prefs.simIcons(ctx) },
            onChange = { store.set(Prefs.SIM_ICONS, it) },
            icon = Icons.Outlined.Science,
        )
        if (store.let { it.tick; Prefs.simIcons(ctx) }) SimAccountsRow(store)
    }
    val pkg = colorFor
    if (pkg != null) {
        val label = remember(pkg) { appLabel(ctx, pkg) }
        AppColorDialog(
            label = label,
            current = Prefs.appColor(ctx, pkg),
            onPick = {
                actions.setAppColor(pkg, it)
                colorFor = null
            },
            onDismiss = { colorFor = null },
        )
    }
}

/** Test only: which X accounts the simulation shows as priority chats. */
@Composable
private fun SimAccountsRow(store: PrefStore) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val names = SimAccounts.parse(store.string(Prefs.SIM_ACCOUNTS))
    ActionRow(
        stringResource(R.string.ui_sim_x),
        when {
            names.isEmpty() -> stringResource(R.string.ui_sim_x_none)
            store.bool(Prefs.ICON_PRIORITY_CONVO) -> names.joinToString { "@$it" }
            else -> stringResource(R.string.ui_sim_x_merged, names.joinToString { "@$it" })
        },
    ) { editing = true }
    if (editing) {
        var text by rememberSaveable { mutableStateOf(names.joinToString { "@$it" }) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(stringResource(R.string.ui_sim_x)) },
            text = {
                Column {
                    Text(stringResource(R.string.ui_sim_x_text))
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = true,
                        placeholder = { Text("@nasa, @android") },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    store.set(Prefs.SIM_ACCOUNTS, SimAccounts.parse(text).joinToString(","))
                    editing = false
                }) { Text(stringResource(R.string.ui_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { editing = false }) { Text(stringResource(R.string.ui_cancel)) }
            },
        )
    }
}

fun appLabel(c: android.content.Context, pkg: String): String = try {
    c.packageManager.getApplicationLabel(AppLookup.find(c, pkg)).toString()
} catch (e: Exception) {
    pkg
}

// ---- style ---------------------------------------------------------------------

@Composable
private fun StylePage(store: PrefStore) {
    val style = store.string(Prefs.STYLE)
    val light = style != Prefs.STYLE_ICONS
    PreviewHeader(store)
    SettingsGroup(stringResource(R.string.ui_g_style)) {
        PrefChoice(
            store, Prefs.STYLE, stringResource(R.string.ui_style),
            listOf(
                Choice(Prefs.STYLE_ICONS, stringResource(R.string.ui_style_icons), stringResource(R.string.ui_style_icons_sum)),
                Choice(Prefs.STYLE_RING, stringResource(R.string.ui_style_ring), stringResource(R.string.ui_style_ring_sum)),
                Choice(Prefs.STYLE_EDGE, stringResource(R.string.ui_style_edge), stringResource(R.string.ui_style_edge_sum)),
                Choice(Prefs.STYLE_DOT, stringResource(R.string.ui_style_dot), stringResource(R.string.ui_style_dot_sum)),
            ),
            icon = Icons.Outlined.AutoAwesome,
        )
    }
    SettingsGroup(stringResource(R.string.ui_g_color)) {
        val auto = store.bool(Prefs.AUTO_COLOR)
        PrefSwitch(store, Prefs.AUTO_COLOR, stringResource(R.string.ui_auto_color),
            stringResource(R.string.ui_auto_color_sum))
        RowDivider()
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.searchHighlight(
                stringResource(R.string.ui_fixed_color), stringResource(R.string.ui_fixed_color_sum)),
            headlineContent = { Text(stringResource(R.string.ui_fixed_color)) },
            supportingContent = { Text(stringResource(R.string.ui_fixed_color_sum)) },
        )
        val current = store.int(Prefs.COLOR)
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ColorDialogs.PRESET_COLORS.forEachIndexed { i, c ->
                ColorDot(
                    c, selected = !auto && c == current, size = 40.dp,
                    description = stringResource(ColorDialogs.PRESET_NAMES[i]),
                ) {
                    store.set(Prefs.COLOR, c)
                    if (auto) store.set(Prefs.AUTO_COLOR, false)
                }
            }
        }
    }
    SettingsGroup(stringResource(R.string.ui_g_anim), note = stringResource(R.string.ui_g_anim_sum)) {
        PrefChoice(
            store, Prefs.ANIM, stringResource(R.string.ui_anim),
            listOf(
                Choice(Prefs.ANIM_PULSE, stringResource(R.string.ui_anim_pulse)),
                Choice(Prefs.ANIM_ROTATE, stringResource(R.string.ui_anim_rotate)),
                Choice(Prefs.ANIM_FLASH, stringResource(R.string.ui_anim_flash)),
                Choice(Prefs.ANIM_STEADY, stringResource(R.string.ui_anim_steady)),
            ),
            enabled = light,
        )
        RowDivider()
        IntPrefSlider(store, Prefs.SPEED_MS, 300, 4000, step = 100, enabled = light,
            label = { stringResource(R.string.ui_speed, it) })
        RowDivider()
        IntPrefSlider(store, Prefs.STROKE_DP, 2, 16, enabled = light,
            label = { stringResource(R.string.ui_stroke, it) })
        RowDivider()
        PrefSwitch(store, Prefs.ECO, stringResource(R.string.ui_eco), stringResource(R.string.ui_eco_sum),
            enabled = light)
    }
}

@Composable
private fun PreviewHeader(store: PrefStore, chargeSample: Boolean = false) {
    var sample by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.width(180.dp)) {
            PhonePreview(store, Modifier.fillMaxWidth(), sample = true, chargeSample = chargeSample) { sample = it }
        }
        SmallCaption(
            stringResource(
                when {
                    store.trials.isNotEmpty() -> R.string.ui_preview_trial
                    sample -> R.string.ui_preview_sample
                    else -> R.string.ui_preview_hint
                },
            ),
            Modifier.padding(top = 6.dp),
        )
    }
}

// ---- icons ---------------------------------------------------------------------

/** What the height of the icons is measured from, and what the clock does. */
private fun iconsSketch(store: PrefStore): Sketch {
    val stock = store.bool(Prefs.SHOW_STOCK_AOD)
    return Sketch(
        Sketch.Kind.ICONS_Y,
        anchor = store.string(Prefs.ICON_Y_ANCHOR),
        clock = when {
            stock -> Sketch.Clock.STAYS     // the phone's own
            store.string(Prefs.CLOCK_MODE) == Prefs.CLOCK_NONE -> null
            store.int(Prefs.CLOCK_Y_DP) > 0 -> Sketch.Clock.STAYS
            else -> Sketch.Clock.MOVES
        },
    )
}

@Composable
private fun IconsPage(store: PrefStore) {
    val ctx = LocalContext.current
    PreviewHeader(store)
    // size and height together, right under the preview
    SettingsGroup(stringResource(R.string.ui_g_vertical)) {
        PrefSlider(
            store, Prefs.ICON_SIZE_DP,
            count = IconSize.count(),
            valueAt = { IconSize.dp(it) },
            positionOf = { IconSize.nearestIndex(it) },
            label = { stringResource(R.string.ui_icon_size, it) },
            startLabel = ctx.getString(R.string.size_dp, IconSize.dp(0)),
            endLabel = ctx.getString(R.string.size_dp, IconSize.dp(IconSize.count() - 1)),
        )
        RowDivider()
        PrefChoice(
            store, Prefs.ICON_Y_ANCHOR, stringResource(R.string.ui_anchor),
            listOf(
                Choice(Prefs.ICON_Y_CAMERA, stringResource(R.string.ui_anchor_camera)),
                Choice(Prefs.ICON_Y_TOP, stringResource(R.string.ui_anchor_top)),
                Choice(Prefs.ICON_Y_BOTTOM, stringResource(R.string.ui_anchor_bottom)),
            ),
        )
        RowDivider()
        IntPrefSlider(store, Prefs.ICON_OFFSET_Y_DP, minOf(0, store.int(Prefs.ICON_OFFSET_Y_DP)), maxOf(800, store.int(Prefs.ICON_OFFSET_Y_DP)),
            label = { stringResource(R.string.ui_offset_y, it) },
            summary = stringResource(
                if (!store.bool(Prefs.SHOW_STOCK_AOD) && store.int(Prefs.CLOCK_Y_DP) > 0) R.string.ui_offset_y_own_sum
                else R.string.ui_offset_y_sum),
            sketch = iconsSketch(store))
        // the clock keeps its place at the top of the group, so its distance
        // from the icons moves just the icons (not so from the bottom edge)
        if (!store.bool(Prefs.SHOW_STOCK_AOD) && ClockMath.showTime(store.string(Prefs.CLOCK_MODE)) &&
            store.string(Prefs.ICON_Y_ANCHOR) != Prefs.ICON_Y_BOTTOM
        ) {
            RowDivider()
            IntPrefSlider(store, Prefs.CLOCK_TIME_OFFSET_DP, 0, 400,
                label = { stringResource(R.string.ui_icon_below_clock, it) },
                summary = stringResource(R.string.ui_icon_below_clock_sum),
                sketch = Sketch(Sketch.Kind.CLOCK_GAP, clock = Sketch.Clock.STAYS))
        }
    }
    SettingsGroup(stringResource(R.string.ui_g_icon)) {
        PrefChoice(
            store, Prefs.ICON_SOURCE, stringResource(R.string.ui_icon_source),
            listOf(
                Choice(Prefs.ICON_SRC_APP, stringResource(R.string.ui_icon_src_app), stringResource(R.string.ui_icon_src_app_sum)),
                Choice(Prefs.ICON_SRC_NOTIFICATION, stringResource(R.string.ui_icon_src_notif), stringResource(R.string.ui_icon_src_notif_sum)),
            ),
        )
        RowDivider()
        PrefChoice(
            store, Prefs.ICON_TINT, stringResource(R.string.ui_icon_tint),
            listOf(
                Choice(Prefs.ICON_TINT_COLOR, stringResource(R.string.ui_tint_color)),
                Choice(Prefs.ICON_TINT_WHITE, stringResource(R.string.ui_tint_white)),
                Choice(Prefs.ICON_TINT_BLACK, stringResource(R.string.ui_tint_black)),
            ),
        )
        RowDivider()
        IntPrefSlider(store, Prefs.ICON_MAX, 1, 24, label = { stringResource(R.string.ui_icon_max, it) })
        RowDivider()
        IntPrefSlider(
            store, Prefs.ICON_MAX_AGE_H, 0, 24,
            label = { if (it == 0) stringResource(R.string.ui_icon_age_off)
                      else ctx.resources.getQuantityString(R.plurals.ui_icon_age, it, it) },
            summary = stringResource(R.string.ui_icon_age_sum),
            onChanged = { store.reeval() },
        )
        RowDivider()
        PrefSwitch(store, Prefs.ICON_PLATE, stringResource(R.string.ui_icon_plate),
            stringResource(R.string.ui_icon_plate_sum))
        RowDivider()
        PrefSwitch(store, Prefs.ICON_PRIORITY_CONVO, stringResource(R.string.ui_icon_convo),
            stringResource(R.string.ui_icon_convo_sum), onChanged = { store.reeval() })
    }
    SettingsGroup(stringResource(R.string.ui_g_counters)) {
        val on = store.bool(Prefs.ICON_COUNT)
        PrefSwitch(store, Prefs.ICON_COUNT, stringResource(R.string.ui_count), stringResource(R.string.ui_count_sum))
        RowDivider()
        PrefSwitch(store, Prefs.ICON_COUNT_ALWAYS, stringResource(R.string.ui_count_always),
            stringResource(R.string.ui_count_always_sum), enabled = on)
        RowDivider()
        PrefChoice(
            store, Prefs.ICON_COUNT_SOURCE, stringResource(R.string.ui_count_source),
            listOf(
                Choice(Prefs.ICON_COUNT_SRC_NOTIFICATIONS, stringResource(R.string.ui_count_src_notif),
                    stringResource(R.string.ui_count_src_notif_sum)),
                Choice(Prefs.ICON_COUNT_SRC_APP, stringResource(R.string.ui_count_src_app),
                    stringResource(R.string.ui_count_src_app_sum)),
            ),
            enabled = on,
        )
        RowDivider()
        PrefSwitch(store, Prefs.ICON_COUNT_ADD, stringResource(R.string.ui_count_add),
            stringResource(R.string.ui_count_add_sum), enabled = on)
        RowDivider()
        IntPrefSlider(store, Prefs.ICON_COUNT_SIZE_DP, 10, 28, enabled = on,
            label = { stringResource(R.string.ui_count_size, it) })
        RowDivider()
        PrefSwitch(store, Prefs.ICON_COUNT_BADGE, stringResource(R.string.ui_count_badge), enabled = on)
    }
}

// ---- position ------------------------------------------------------------------

@Composable
private fun PositionPage(store: PrefStore, actions: UiActions) {
    PreviewHeader(store)
    SettingsGroup(stringResource(R.string.ui_g_horizontal)) {
        PrefSwitch(store, Prefs.ICON_CENTER_H, stringResource(R.string.ui_center_h),
            stringResource(R.string.ui_center_h_sum))
        RowDivider()
        // further only where the icons were dragged there
        val span = maxOf(200, kotlin.math.abs(store.int(Prefs.ICON_OFFSET_X_DP)))
        IntPrefSlider(store, Prefs.ICON_OFFSET_X_DP, -span, span,
            label = { stringResource(R.string.ui_offset_x, it) }, sketch = Sketch(Sketch.Kind.ICONS_X))
    }
    SettingsGroup(stringResource(R.string.ui_g_rows)) {
        IntPrefSlider(store, Prefs.ICON_PER_ROW, 0, 8,
            label = {
                stringResource(
                    R.string.ui_per_row,
                    if (it == 0) stringResource(R.string.ui_per_row_auto) else it.toString(),
                )
            })
        RowDivider()
        IntPrefSlider(store, Prefs.ICON_GAP_DP, 0, 64,
            label = { stringResource(R.string.ui_gap, it) }, sketch = Sketch(Sketch.Kind.GAP))
        RowDivider()
        IntPrefSlider(store, Prefs.ICON_ROW_GAP_DP, 0, 96,
            label = { stringResource(R.string.ui_row_gap, it) }, sketch = Sketch(Sketch.Kind.ROW_GAP))
        RowDivider()
        PrefSwitch(store, Prefs.ICON_LAST_ROW_CENTER, stringResource(R.string.ui_last_row),
            enabled = store.bool(Prefs.ICON_CENTER_H))
        RowDivider()
        PrefSwitch(store, Prefs.ICON_CLIP, stringResource(R.string.ui_clip), stringResource(R.string.ui_clip_sum))
    }
    SettingsGroup(null) {
        ActionRow(stringResource(R.string.ui_reset_pos), icon = Icons.Outlined.RestartAlt,
            onClick = actions::resetPosition)
    }
}

// ---- clock ---------------------------------------------------------------------

/** The song, and whether the phone's notification reaches the app at all. */
@Composable
private fun NowPlayingGroup(store: PrefStore, stock: Boolean) {
    store.tick      // a notification may have arrived
    val ctx = LocalContext.current
    // elsewhere the phone's own line is visible already
    val usable = !stock && store.bool(Prefs.BLACKOUT_FULL)
    SettingsGroup(null) {
        PrefSwitch(store, Prefs.NOW_PLAYING, stringResource(R.string.ui_now_playing),
            stringResource(if (usable) R.string.ui_now_playing_sum else R.string.ui_now_playing_phone),
            enabled = usable)
        if (!usable || !store.bool(Prefs.NOW_PLAYING)) return@SettingsGroup
        RowDivider()
        IntPrefSlider(store, Prefs.NOW_PLAYING_Y, 30, 970, step = 5,
            label = { stringResource(R.string.ui_now_playing_y, it / 10f) },
            summary = stringResource(R.string.ui_now_playing_y_sum),
            sketch = Sketch(Sketch.Kind.SONG_Y))
        RowDivider()
        if (store.bool(Prefs.ICONS_ONLY)) NoteRow(stringResource(R.string.ui_now_playing_hidden))
        val at = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(NowPlaying.seenAt))
        NoteRow(
            when {
                NowPlaying.seenAt == 0L -> stringResource(R.string.ui_now_playing_none)
                NowPlaying.seenSong -> stringResource(R.string.ui_now_playing_got, at)
                else -> stringResource(R.string.ui_now_playing_other, at, NowPlaying.seenChannel)
            },
        )
        if (!NowPlaying.seenSong) {
            ActionRow(stringResource(R.string.ui_now_playing_open), stringResource(R.string.ui_now_playing_open_sum)) {
                openQuietly(ctx, ctx.packageManager.getLaunchIntentForPackage(NowPlaying.PKG_APP))
            }
            ActionRow(stringResource(R.string.ui_now_playing_system), stringResource(R.string.ui_now_playing_system_sum)) {
                openQuietly(ctx, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, NowPlaying.PKG_SYSTEM))
            }
        }
    }
}

private fun openQuietly(ctx: android.content.Context, intent: Intent?) {
    try {
        ctx.startActivity(intent!!)
    } catch (e: Exception) {
        android.widget.Toast.makeText(ctx, R.string.ui_now_playing_missing, android.widget.Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun ClockPage(store: PrefStore) {
    val mode = store.string(Prefs.CLOCK_MODE)
    val stock = store.bool(Prefs.SHOW_STOCK_AOD)
    IconsOnlyNote(store)
    SettingsGroup(null, note = if (stock) stringResource(R.string.ui_clock_stock_note) else null) {
        PrefChoice(
            store, Prefs.CLOCK_MODE, stringResource(R.string.ui_clock_mode),
            listOf(
                Choice(Prefs.CLOCK_NONE, stringResource(R.string.ui_clock_none)),
                Choice(Prefs.CLOCK_TIME, stringResource(R.string.ui_clock_time)),
                Choice(Prefs.CLOCK_TIME_DATE, stringResource(R.string.ui_clock_time_date)),
                Choice(Prefs.CLOCK_DATE, stringResource(R.string.ui_clock_date)),
            ),
            enabled = !stock,
            icon = Icons.Outlined.Schedule,
        )
        if (!stock && mode != Prefs.CLOCK_NONE) {
            RowDivider()
            PrefSwitch(
                store, Prefs.CLOCK_ALWAYS,
                stringResource(R.string.ui_clock_always),
                stringResource(R.string.ui_clock_always_sum),
            )
        }
    }
    if (!stock) {
        SettingsGroup(null) {
            PrefSwitch(store, Prefs.CHARGE_ANIM, stringResource(R.string.ui_charge),
                stringResource(R.string.ui_charge_sum))
        }
    }
    if (!stock) {
        SettingsGroup(null) {
            PrefSwitch(store, Prefs.NEXT_ALARM, stringResource(R.string.ui_next_alarm),
                stringResource(R.string.ui_next_alarm_sum))
            if (store.bool(Prefs.NEXT_ALARM)) {
                RowDivider()
                IntPrefSlider(store, Prefs.NEXT_ALARM_HOURS, 1, 24,
                    label = { stringResource(R.string.ui_next_alarm_hours, it) },
                    summary = stringResource(R.string.ui_next_alarm_hours_sum))
            }
        }
    }
    NowPlayingGroup(store, stock)
    // right above the styles, so a choice and its effect are seen together
    PreviewHeader(store, chargeSample = true)
    if (stock) return
    val fontVals = listOf("normal", "light", "medium", "condensed", "serif", "monospace",
        "ubuntu_sans_mono", "roboto_flex", "press_start_2p", "baloo_2", "courgette")
    val fontNames = stringArrayResource(R.array.clock_font_entries)
    val fonts = fontVals.mapIndexed { i, v -> Choice(v, fontNames.getOrElse(i) { v }) }
    if (mode != Prefs.CLOCK_NONE) {
        SettingsGroup(null) {
            IntPrefSlider(store, Prefs.CLOCK_Y_DP, 0, 900, step = 2,
                label = {
                    if (it == 0) stringResource(R.string.ui_clock_y_auto) else stringResource(R.string.ui_clock_y, it)
                },
                summary = stringResource(R.string.ui_clock_y_sum),
                sketch = Sketch(Sketch.Kind.CLOCK_Y))
        }
    }
    val aligns = listOf(
        Choice("left", stringResource(R.string.ui_align_left)),
        Choice("center", stringResource(R.string.ui_align_center)),
        Choice("right", stringResource(R.string.ui_align_right)),
    )
    if (mode == Prefs.CLOCK_TIME || mode == Prefs.CLOCK_TIME_DATE) {
        val face = store.string(Prefs.CLOCK_FACE)
        SettingsGroup(stringResource(R.string.ui_g_time)) {
            FacePicker(store)
            RowDivider()
            if (face == Prefs.FACE_CHUNKY && !PixelClock.applied(store)) {
                FixRow(
                    stringResource(R.string.ui_pixel_clock),
                    stringResource(R.string.ui_pixel_clock_fix),
                    Icons.Outlined.AutoAwesome,
                ) { PixelClock.apply(store) }
                RowDivider()
            }
            if (ClockFace.isFace(face)) {
                IntPrefSlider(store, Prefs.CLOCK_FACE_SIZE_DP, 80, 480, step = 5,
                    label = { stringResource(R.string.ui_size, it) })
                if (face == Prefs.FACE_CHUNKY) {
                    RowDivider()
                    IntPrefSlider(store, Prefs.CLOCK_FACE_WIDTH, 25, 150, step = 5,
                        label = { stringResource(R.string.ui_face_width, it) })
                }
            } else {
                IntPrefSlider(store, Prefs.CLOCK_TIME_SIZE_DP, 8, 100, label = { stringResource(R.string.ui_size, it) })
                RowDivider()
                PrefChoice(store, Prefs.CLOCK_TIME_FONT, stringResource(R.string.ui_font), fonts)
            }
            RowDivider()
            PrefChoice(store, Prefs.CLOCK_TIME_ALIGN, stringResource(R.string.ui_align), aligns)
            RowDivider()
            IntPrefSlider(store, Prefs.CLOCK_TIME_OFFSET_DP, 0, 400,
                label = { stringResource(R.string.ui_clock_offset, it) },
                // measured from the bottom edge, the icons stay and the clock moves
                sketch = Sketch(Sketch.Kind.CLOCK_GAP, clock =
                    if (store.string(Prefs.ICON_Y_ANCHOR) == Prefs.ICON_Y_BOTTOM) Sketch.Clock.MOVES
                    else Sketch.Clock.STAYS))
        }
    }
    if (mode == Prefs.CLOCK_DATE || mode == Prefs.CLOCK_TIME_DATE) {
        SettingsGroup(stringResource(R.string.ui_g_date)) {
            IntPrefSlider(store, Prefs.CLOCK_DATE_SIZE_DP, 8, 72, label = { stringResource(R.string.ui_size, it) })
            RowDivider()
            PrefChoice(store, Prefs.CLOCK_DATE_FONT, stringResource(R.string.ui_font), fonts)
            RowDivider()
            PrefChoice(store, Prefs.CLOCK_DATE_ALIGN, stringResource(R.string.ui_align), aligns)
            RowDivider()
            IntPrefSlider(store, Prefs.CLOCK_DATE_OFFSET_DP, 0, 400,
                label = { stringResource(R.string.ui_clock_offset, it) },
                sketch = Sketch(Sketch.Kind.DATE_GAP,
                    clock = if (ClockMath.showTime(mode)) Sketch.Clock.STAYS else null))
        }
    }
}

/** The clock faces side by side, each drawn as it will look. */
@Composable
private fun FacePicker(store: PrefStore) {
    val current = store.string(Prefs.CLOCK_FACE)
    val faces = listOf(
        Prefs.FACE_TEXT to R.string.ui_face_text,
        Prefs.FACE_CHUNKY to R.string.ui_face_chunky,
        Prefs.FACE_ROUND to R.string.ui_face_round,
        Prefs.FACE_BUBBLE to R.string.ui_face_bubble,
        Prefs.FACE_OUTLINE to R.string.ui_face_outline,
        Prefs.FACE_ANALOG to R.string.ui_face_analog,
    )
    Column(Modifier.padding(vertical = 12.dp)) {
        Text(
            stringResource(R.string.ui_face),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for ((value, name) in faces) {
                val on = value == current
                Column(
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .selectable(selected = on, role = Role.RadioButton) { store.set(Prefs.CLOCK_FACE, value) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.Black)
                            .border(
                                if (on) 3.dp else 1.dp,
                                if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(20.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (ClockFace.isFace(value)) {
                            ClockFaceView(value, 60.dp, store.int(Prefs.CLOCK_FACE_WIDTH), 68.dp)
                        } else {
                            Text(
                                android.text.format.DateFormat.getTimeFormat(LocalContext.current)
                                    .format(java.util.Date()),
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                    Text(
                        stringResource(name),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(6.dp),
                    )
                }
            }
        }
    }
}

// ---- when ----------------------------------------------------------------------

private fun hhmm(minutes: Int) = String.format(Locale.US, "%02d:%02d", minutes / 60, minutes % 60)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WhenPage(store: PrefStore) {
    SettingsGroup(stringResource(R.string.ui_g_moments)) {
        PrefSwitch(store, Prefs.AOD_LIGHT, stringResource(R.string.ui_aod_light),
            stringResource(R.string.ui_aod_light_sum), icon = Icons.Outlined.DarkMode)
        RowDivider()
        PrefSwitch(store, Prefs.SCREEN_ON_LIGHT, stringResource(R.string.ui_lock_light),
            stringResource(R.string.ui_lock_light_sum), icon = Icons.Outlined.Lock)
        RowDivider()
        PrefSwitch(store, Prefs.RELIGHT_RELOCK, stringResource(R.string.ui_relight),
            stringResource(R.string.ui_relight_sum))
        RowDivider()
        PrefSwitch(store, Prefs.CLEAR_ON_UNLOCK, stringResource(R.string.ui_clear_unlock),
            stringResource(R.string.ui_clear_unlock_sum))
    }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    SettingsGroup(stringResource(R.string.ui_g_quiet)) {
        val start = store.int(Prefs.NIGHT_START)
        val end = store.int(Prefs.NIGHT_END)
        val night = store.bool(Prefs.NIGHT)
        PrefSwitch(store, Prefs.NIGHT, stringResource(R.string.ui_night),
            stringResource(R.string.ui_night_sum, hhmm(start), hhmm(end)),
            onChanged = store::reeval)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AssistChip(
                onClick = { editing = Prefs.NIGHT_START }, enabled = night,
                label = { Text(stringResource(R.string.ui_night_start) + "  " + hhmm(start)) },
            )
            AssistChip(
                onClick = { editing = Prefs.NIGHT_END }, enabled = night,
                label = { Text(stringResource(R.string.ui_night_end) + "  " + hhmm(end)) },
            )
        }
        RowDivider()
        PrefSwitch(store, Prefs.RESPECT_DND, stringResource(R.string.ui_dnd), stringResource(R.string.ui_dnd_sum))
        RowDivider()
        PrefSwitch(store, Prefs.HIDE_IN_FOCUS, stringResource(R.string.ui_focus),
            stringResource(R.string.ui_focus_sum), onChanged = { store.reeval() })
        RowDivider()
        PrefSwitch(store, Prefs.BATTERY_LIGHT, stringResource(R.string.ui_battery_light),
            stringResource(R.string.ui_battery_light_sum))
    }
    val key = editing
    if (key != null) {
        val m = store.int(key)
        val state = rememberTimePickerState(initialHour = m / 60, initialMinute = m % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { editing = null },
            title = {
                Text(stringResource(if (key == Prefs.NIGHT_START) R.string.ui_night_start else R.string.ui_night_end))
            },
            text = { TimeInput(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    store.set(key, state.hour * 60 + state.minute)
                    store.reeval()
                    editing = null
                }) { Text(stringResource(R.string.ui_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { editing = null }) { Text(stringResource(R.string.ui_cancel)) }
            },
        )
    }
}

// ---- apps ----------------------------------------------------------------------

@Composable
private fun AppsPage(store: PrefStore, actions: UiActions) {
    SettingsGroup(null) {
        val selectedMode = store.string(Prefs.FILTER_MODE) == "selected"
        PrefChoice(
            store, Prefs.FILTER_MODE, stringResource(R.string.ui_filter),
            listOf(
                Choice("all", stringResource(R.string.ui_filter_all)),
                Choice("selected", stringResource(R.string.ui_filter_selected)),
            ),
            icon = Icons.Outlined.FilterList,
            onChanged = store::reeval,
        )
        RowDivider()
        ActionRow(
            stringResource(R.string.ui_choose_apps),
            if (selectedMode) stringResource(R.string.ui_choose_apps_sum, store.stringSetSize(Prefs.FILTER_APPS))
            else stringResource(R.string.ui_choose_apps_all_sum),
            icon = Icons.Outlined.Apps,
            trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
        ) { actions.pickApps(false) }
    }
    SettingsGroup(stringResource(R.string.ui_g_persistent), note = stringResource(R.string.ui_g_persistent_sum)) {
        val mode = store.string(Prefs.PERSISTENT_MODE)
        PrefChoice(
            store, Prefs.PERSISTENT_MODE, stringResource(R.string.ui_persistent),
            listOf(
                Choice(PersistentPolicy.NONE, stringResource(R.string.ui_pers_none)),
                Choice(PersistentPolicy.CALLS, stringResource(R.string.ui_pers_calls)),
                Choice(PersistentPolicy.CALLS_APPS, stringResource(R.string.ui_pers_calls_apps)),
                Choice(PersistentPolicy.ALL, stringResource(R.string.ui_pers_all)),
            ),
            onChanged = store::reeval,
        )
        RowDivider()
        ActionRow(
            stringResource(R.string.ui_pers_apps),
            icon = Icons.Outlined.Apps,
            enabled = PersistentPolicy.usesAppList(mode),
            trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
        ) { actions.pickApps(true) }
    }
    SettingsGroup(null) {
        PrefSwitch(store, Prefs.TAKEOVER_LIMIT, stringResource(R.string.ui_takeover_limit),
            stringResource(R.string.ui_takeover_limit_sum), onChanged = store::reeval)
    }
}

// ---- duration and battery --------------------------------------------------------

@Composable
private fun BatteryPage(store: PrefStore) {
    val ctx = LocalContext.current
    SettingsGroup(stringResource(R.string.ui_g_duration)) {
        PrefSlider(
            store, Prefs.TIMEOUT_SEC,
            count = LightDuration.count(),
            valueAt = { LightDuration.seconds(it) },
            positionOf = { LightDuration.nearestIndex(it) },
            label = { stringResource(R.string.ui_timeout, LightDuration.label(ctx, LightDuration.nearestIndex(it))) },
            summary = stringResource(R.string.ui_timeout_sum),
            startLabel = LightDuration.label(ctx, 0),
            endLabel = LightDuration.label(ctx, LightDuration.count() - 1),
        )
        RowDivider()
        val interval = store.bool(Prefs.INTERVAL)
        PrefSwitch(store, Prefs.INTERVAL, stringResource(R.string.ui_interval), stringResource(R.string.ui_interval_sum))
        if (interval) {
            IntPrefSlider(store, Prefs.INTERVAL_ON_SEC, 1, 120, label = { stringResource(R.string.ui_interval_on, it) })
            IntPrefSlider(store, Prefs.INTERVAL_OFF_SEC, 1, 120, label = { stringResource(R.string.ui_interval_off, it) })
        }
    }
    SettingsGroup(stringResource(R.string.ui_g_visibility)) {
        IntPrefSlider(store, Prefs.AOD_VISIBILITY, 0, 100,
            label = { stringResource(R.string.ui_visibility, it) },
            summary = stringResource(R.string.ui_visibility_sum))
        if (store.string(Prefs.STYLE) == Prefs.STYLE_ICONS) {
            RowDivider()
            PrefSwitch(store, Prefs.ICON_VISIBILITY_OWN, stringResource(R.string.ui_icon_vis_own),
                stringResource(R.string.ui_icon_vis_own_sum))
            if (store.bool(Prefs.ICON_VISIBILITY_OWN)) {
                IntPrefSlider(store, Prefs.ICON_VISIBILITY, 0, 100,
                    label = { stringResource(R.string.ui_icon_vis, it) })
            }
        }
        RowDivider()
        val stock = store.bool(Prefs.SHOW_STOCK_AOD)
        PrefSwitch(store, Prefs.AWAKE_PANEL, stringResource(R.string.ui_awake),
            stringResource(if (stock) R.string.ui_not_with_stock else R.string.ui_awake_sum), enabled = !stock)
        RowDivider()
        IntPrefSlider(
            store, Prefs.LOW_BAT_PAUSE, 0, 50,
            label = { if (it == 0) stringResource(R.string.ui_low_bat_off)
                      else stringResource(R.string.ui_low_bat, it) },
            summary = stringResource(R.string.ui_low_bat_sum),
            onChanged = { store.reeval() },
        )
    }
    SettingsGroup(stringResource(R.string.ui_g_burnin)) {
        val shift = store.bool(Prefs.ICON_SHIFT)
        PrefSwitch(store, Prefs.ICON_SHIFT, stringResource(R.string.ui_shift), stringResource(R.string.ui_shift_sum))
        RowDivider()
        val half = store.shown.int(Prefs.ICON_SHIFT_MIN) == ShiftMinutes.HALF_MINUTE
        PrefSlider(
            store, Prefs.ICON_SHIFT_MIN,
            count = ShiftMinutes.count(),
            valueAt = { ShiftMinutes.min(it) },
            positionOf = { ShiftMinutes.nearestIndex(it) },
            label = {
                if (it == ShiftMinutes.HALF_MINUTE) stringResource(R.string.ui_shift_30s)
                else stringResource(R.string.ui_shift_min, it)
            },
            // a dozing phone allows an app 72 alarms an hour unless it is
            // exempt from battery optimization; the clock ticks share them
            summary = if (half) stringResource(R.string.ui_shift_30s_sum) else null,
            enabled = shift,
        )
    }
}

// ---- camera ring ---------------------------------------------------------------

@Composable
private fun RingPage(store: PrefStore, actions: UiActions) {
    SettingsGroup(null, note = stringResource(R.string.ui_ring_note)) {
        ActionRow(stringResource(R.string.ui_detect), stringResource(R.string.ui_detect_sum),
            icon = Icons.Outlined.PhotoCamera, onClick = actions::detectCutout)
        RowDivider()
        IntPrefSlider(store, Prefs.CUTOUT_OFF_X, -100, 100,
            label = { stringResource(R.string.ui_ring_x, it) }, sketch = Sketch(Sketch.Kind.RING_X))
        RowDivider()
        IntPrefSlider(store, Prefs.CUTOUT_OFF_Y, -100, 100,
            label = { stringResource(R.string.ui_ring_y, it) }, sketch = Sketch(Sketch.Kind.RING_Y))
        RowDivider()
        IntPrefSlider(store, Prefs.CUTOUT_SCALE, 50, 200,
            label = { stringResource(R.string.ui_ring_scale, it) }, sketch = Sketch(Sketch.Kind.RING_SIZE))
    }
}

// ---- backup --------------------------------------------------------------------

@Composable
private fun BackupPage(actions: UiActions) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    SettingsGroup(null) {
        ActionRow(stringResource(R.string.ui_export), stringResource(R.string.ui_export_sum),
            icon = Icons.Outlined.FileUpload) { actions.exportSettings(false) }
        RowDivider()
        ActionRow(stringResource(R.string.ui_export_other), icon = Icons.Outlined.FolderOpen) {
            actions.exportSettings(true)
        }
        RowDivider()
        ActionRow(stringResource(R.string.ui_import), stringResource(R.string.ui_import_sum),
            icon = Icons.Outlined.FileDownload) { confirm = true }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.import_confirm_title)) },
            text = { Text(stringResource(R.string.import_confirm_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    actions.importSettings()
                }) { Text(stringResource(R.string.ui_import)) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.ui_cancel)) }
            },
        )
    }
}

// ---- advanced ------------------------------------------------------------------

@Composable
private fun AdvancedPage(store: PrefStore, log: String) {
    IconsOnlyNote(store)
    SettingsGroup(null) {
        val canvas = store.bool(Prefs.CANVAS_FALLBACK)
        val stock = store.bool(Prefs.SHOW_STOCK_AOD)
        PrefSwitch(store, Prefs.CANVAS_FALLBACK, stringResource(R.string.ui_canvas),
            stringResource(if (stock) R.string.ui_not_with_stock else R.string.ui_canvas_sum),
            icon = Icons.Outlined.Smartphone, enabled = !stock)
        RowDivider()
        PrefSwitch(store, Prefs.DOUBLE_TAP_WAKE, stringResource(R.string.ui_double_tap),
            stringResource(R.string.ui_double_tap_sum), enabled = canvas && !stock)
        RowDivider()
        PrefSwitch(store, Prefs.BLACKOUT_FULL, stringResource(R.string.ui_blackout),
            stringResource(R.string.ui_blackout_sum))
        // where the phone's own symbol stays visible there is nothing to replace
        if (!stock && store.bool(Prefs.BLACKOUT_FULL)) {
            RowDivider()
            PrefSwitch(store, Prefs.FP_SPOT, stringResource(R.string.ui_fp_spot),
                stringResource(R.string.ui_fp_spot_sum))
            if (store.bool(Prefs.FP_SPOT)) {
                RowDivider()
                IntPrefSlider(store, Prefs.FP_SPOT_Y, 500, 950, step = 5,
                    label = { stringResource(R.string.ui_fp_spot_y, it / 10f) },
                    summary = stringResource(R.string.ui_fp_spot_y_sum),
                    sketch = Sketch(Sketch.Kind.FINGERPRINT_Y))
            }
        }
    }
    // UI state only ("sec_open_" keys are never exported): the log stays open
    // across visits until it is switched off.
    val showLog = store.bool("sec_open_log")
    SettingsGroup(null) {
        SwitchRow(stringResource(R.string.ui_log), checked = showLog, onChange = { store.set("sec_open_log", it) },
            icon = Icons.Outlined.BugReport)
        if (showLog) {
            Text(
                log.ifEmpty { stringResource(R.string.ui_log_empty) },
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            )
        }
    }
}

/** Every label and explanation of each page, for the settings search. */
private val SEARCH_INDEX: List<Pair<Page, List<Int>>> = listOf(
    Page.LAYOUT to listOf(R.string.ui_lay_hint, R.string.ui_lay_clock, R.string.ui_lay_icons, R.string.ui_lay_battery, R.string.ui_lay_song, R.string.ui_lay_alarm, R.string.ui_lay_dot, R.string.ui_lay_dot_sum),
    Page.STYLE to listOf(R.string.ui_g_style, R.string.ui_style, R.string.ui_style_icons, R.string.ui_style_icons_sum, R.string.ui_style_ring, R.string.ui_style_ring_sum, R.string.ui_style_edge, R.string.ui_style_edge_sum, R.string.ui_style_dot, R.string.ui_style_dot_sum, R.string.ui_g_color, R.string.ui_auto_color, R.string.ui_auto_color_sum, R.string.ui_fixed_color, R.string.ui_fixed_color_sum, R.string.ui_g_anim, R.string.ui_g_anim_sum, R.string.ui_anim, R.string.ui_anim_pulse, R.string.ui_anim_rotate, R.string.ui_anim_flash, R.string.ui_anim_steady, R.string.ui_speed, R.string.ui_stroke, R.string.ui_eco, R.string.ui_eco_sum),
    Page.ICONS to listOf(R.string.ui_g_vertical, R.string.ui_anchor, R.string.ui_anchor_camera, R.string.ui_anchor_top, R.string.ui_anchor_bottom, R.string.ui_offset_y, R.string.ui_offset_y_sum, R.string.ui_offset_y_own_sum, R.string.ui_g_icon, R.string.ui_icon_source, R.string.ui_icon_src_app, R.string.ui_icon_src_app_sum, R.string.ui_icon_src_notif, R.string.ui_icon_src_notif_sum, R.string.ui_icon_tint, R.string.ui_tint_color, R.string.ui_tint_white, R.string.ui_tint_black, R.string.ui_icon_size, R.string.ui_icon_max, R.string.ui_icon_age_off, R.string.ui_icon_age_sum, R.string.ui_icon_plate, R.string.ui_icon_plate_sum, R.string.ui_icon_convo, R.string.ui_icon_convo_sum, R.string.ui_g_counters, R.string.ui_count, R.string.ui_count_sum, R.string.ui_count_always, R.string.ui_count_always_sum, R.string.ui_count_source, R.string.ui_count_src_notif, R.string.ui_count_src_notif_sum, R.string.ui_count_src_app, R.string.ui_count_src_app_sum, R.string.ui_count_add, R.string.ui_count_add_sum, R.string.ui_count_size, R.string.ui_count_badge),
    Page.POSITION to listOf(R.string.ui_g_horizontal, R.string.ui_center_h, R.string.ui_center_h_sum, R.string.ui_offset_x, R.string.ui_g_rows, R.string.ui_per_row, R.string.ui_gap, R.string.ui_row_gap, R.string.ui_last_row, R.string.ui_clip, R.string.ui_clip_sum, R.string.ui_reset_pos),
    Page.CLOCK to listOf(R.string.ui_clock_stock_note, R.string.ui_clock_mode, R.string.ui_clock_none, R.string.ui_clock_time, R.string.ui_clock_time_date, R.string.ui_clock_date, R.string.ui_align_left, R.string.ui_align_center, R.string.ui_align_right, R.string.ui_clock_always, R.string.ui_clock_always_sum, R.string.ui_clock_y, R.string.ui_clock_y_sum, R.string.ui_charge, R.string.ui_charge_sum, R.string.ui_next_alarm, R.string.ui_next_alarm_sum, R.string.ui_next_alarm_hours, R.string.ui_now_playing, R.string.ui_now_playing_sum, R.string.ui_now_playing_y, R.string.ui_g_time, R.string.ui_face, R.string.ui_face_text, R.string.ui_face_chunky, R.string.ui_face_round, R.string.ui_face_bubble, R.string.ui_face_outline, R.string.ui_face_analog, R.string.ui_face_width, R.string.ui_pixel_clock, R.string.ui_size, R.string.ui_font, R.string.ui_align, R.string.ui_clock_offset, R.string.ui_g_date),
    Page.WHEN to listOf(R.string.ui_g_moments, R.string.ui_aod_light, R.string.ui_aod_light_sum, R.string.ui_lock_light, R.string.ui_lock_light_sum, R.string.ui_relight, R.string.ui_relight_sum, R.string.ui_clear_unlock, R.string.ui_clear_unlock_sum, R.string.ui_g_quiet, R.string.ui_night, R.string.ui_night_sum, R.string.ui_night_start, R.string.ui_night_end, R.string.ui_dnd, R.string.ui_dnd_sum, R.string.ui_battery_light, R.string.ui_battery_light_sum),
    Page.APPS to listOf(R.string.ui_filter, R.string.ui_filter_all, R.string.ui_filter_selected, R.string.ui_choose_apps, R.string.ui_choose_apps_sum, R.string.ui_choose_apps_all_sum, R.string.ui_g_persistent, R.string.ui_g_persistent_sum, R.string.ui_persistent, R.string.ui_pers_none, R.string.ui_pers_calls, R.string.ui_pers_calls_apps, R.string.ui_pers_all, R.string.ui_pers_apps, R.string.ui_takeover_limit, R.string.ui_takeover_limit_sum),
    Page.BATTERY to listOf(R.string.ui_g_duration, R.string.ui_timeout, R.string.ui_timeout_sum, R.string.ui_interval, R.string.ui_interval_sum, R.string.ui_interval_on, R.string.ui_interval_off, R.string.ui_g_visibility, R.string.ui_visibility, R.string.ui_visibility_sum, R.string.ui_icon_vis_own, R.string.ui_icon_vis_own_sum, R.string.ui_icon_vis, R.string.ui_awake, R.string.ui_awake_sum, R.string.ui_low_bat_off, R.string.ui_low_bat_sum, R.string.ui_g_burnin, R.string.ui_shift, R.string.ui_shift_sum, R.string.ui_shift_min, R.string.ui_shift_30s, R.string.ui_shift_30s_sum),
    Page.RING to listOf(R.string.ui_ring_note, R.string.ui_detect, R.string.ui_detect_sum, R.string.ui_ring_x, R.string.ui_ring_y, R.string.ui_ring_scale),
    Page.BACKUP to listOf(R.string.ui_export, R.string.ui_export_sum, R.string.ui_export_other, R.string.ui_import, R.string.ui_import_sum),
    Page.ADVANCED to listOf(R.string.ui_canvas, R.string.ui_canvas_sum, R.string.ui_double_tap, R.string.ui_double_tap_sum, R.string.ui_blackout, R.string.ui_blackout_sum, R.string.ui_fp_spot, R.string.ui_fp_spot_sum, R.string.ui_fp_spot_y, R.string.ui_log),
)

private class Hit(val page: Page, val text: String)

private fun fold(t: String): String =
    java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase(Locale.ROOT)

/** Labels without their number placeholders: "Size: %1$d dp" -> "Size". */
private fun clean(t: String): String =
    t.replace(Regex(":?\\s*%\\d\\$(?:[ds]|\\.\\df)%*.*$"), "").replace(Regex("%\\d\\$[ds]"), "").trim()

private fun searchSettings(c: android.content.Context, query: String, stock: Boolean): List<Hit> {
    val words = fold(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    val hits = ArrayList<Hit>()
    val seen = HashSet<String>()
    for ((page, ids) in SEARCH_INDEX) {
        // AoD's own clock does not apply over the phone's AOD
        if (stock && page == Page.CLOCK) continue
        val cat = CATEGORIES.first { it.page == page }
        val pageText = fold(c.getString(cat.title) + " " + c.getString(cat.summary))
        for (id in ids) {
            val text = clean(c.resources.getString(id))
            if (text.isEmpty()) continue
            val hay = fold(text) + " " + pageText
            if (words.all { hay.contains(it) } && seen.add(page.name + text)) hits.add(Hit(page, text))
        }
    }
    return hits
}

@Composable
private fun SearchResults(query: String, stock: Boolean, open: (Page, String) -> Unit) {
    val ctx = LocalContext.current
    val hits = remember(query, stock) { searchSettings(ctx, query, stock) }
    if (hits.isEmpty()) {
        SettingsGroup(null) { NoteRow(stringResource(R.string.ui_search_none)) }
    } else SettingsGroup(null) {
        hits.take(40).forEachIndexed { i, h ->
            if (i > 0) RowDivider()
            val cat = CATEGORIES.first { it.page == h.page }
            ActionRow(
                h.text,
                stringResource(cat.title),
                icon = cat.icon,
                trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
            ) { open(h.page, h.text) }
        }
    }
}
