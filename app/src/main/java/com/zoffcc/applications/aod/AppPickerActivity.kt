package com.zoffcc.applications.aod

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.Collator
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Full-screen app selection: every launchable app plus every app that has
 * posted a notification since install (some have no launcher icon), with
 * search, a selected / not-selected view, and a per-app color on long press.
 * The star on a row limits that app to its priority conversations. While all
 * apps light up there is nothing to select: only star and color are offered.
 * Selection is saved at once.
 */
class AppPickerActivity : ComponentActivity() {

    class Entry(val pkg: String, val label: String) {
        val searchKey: String = (label + " " + pkg).lowercase(Locale.ROOT)
    }

    private var persistent = false
    private var selectable = true
    private val selected = mutableStateListOf<String>()
    private val priorityOnly = mutableStateListOf<String>()
    private val all = mutableStateListOf<Entry>()
    private var loaded by mutableStateOf(false)
    private var colorTick by mutableIntStateOf(0)
    private val worker = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        persistent = MODE_PERSISTENT == intent.getStringExtra(EXTRA_MODE)
        val prefs = Prefs.get(this)
        selected.addAll(
            if (persistent) Prefs.persistentApps(this)
            else prefs.getStringSet(Prefs.FILTER_APPS, HashSet()) ?: emptySet(),
        )
        selectable = persistent || Prefs.filterSelected(this)
        priorityOnly.addAll(prefs.getStringSet(Prefs.PRIORITY_ONLY_APPS, HashSet()) ?: emptySet())
        loadApps()
        setContent { AodTheme { Picker() } }
    }

    private fun loadApps() {
        worker.execute {
            val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val out = ArrayList<Entry>()
            val seen = HashSet<String>()
            for (ri in packageManager.queryIntentActivities(main, 0)) {
                val pkg = ri.activityInfo.packageName
                if (pkg == packageName || !seen.add(pkg)) continue
                val label = try {
                    ri.loadLabel(packageManager).toString()
                } catch (e: Exception) {
                    pkg
                }
                out.add(Entry(pkg, label))
            }
            // apps without a launcher entry still post notifications; the
            // names come from the listener's memory, never from content
            for (pkg in Prefs.seenPackages(this)) {
                if (pkg == packageName || !seen.add(pkg)) continue
                out.add(Entry(pkg, appLabel(this, pkg)))
            }
            val coll = Collator.getInstance()
            coll.strength = Collator.SECONDARY
            out.sortWith { a, b -> coll.compare(a.label, b.label) }
            runOnUiThread {
                all.clear()
                all.addAll(out)
                loaded = true
            }
        }
    }

    private fun persist() {
        Prefs.get(this).edit()
            .putStringSet(if (persistent) Prefs.PERSISTENT_APPS else Prefs.FILTER_APPS, HashSet(selected))
            .apply()
    }

    private fun togglePriorityOnly(pkg: String) {
        if (!priorityOnly.remove(pkg)) priorityOnly.add(pkg)
        Prefs.get(this).edit().putStringSet(Prefs.PRIORITY_ONLY_APPS, HashSet(priorityOnly)).apply()
        reeval()
    }

    private fun reeval() = PrefStore.sendLocal(this, notificationobserver.ACTION_REEVAL)

    override fun onDestroy() {
        worker.shutdownNow()
        reeval()
        super.onDestroy()
    }

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
    @Composable
    private fun Picker() {
        var query by rememberSaveable { mutableStateOf("") }
        var mode by rememberSaveable { mutableStateOf(Prefs.pickerFilter(this)) }
        var colorFor by rememberSaveable { mutableStateOf<String?>(null) }

        val q = query.trim().lowercase(Locale.ROOT)
        val sel = selected.toHashSet()
        val starred = priorityOnly.toHashSet()
        // conversations can be marked as priority since Android 11
        val canStar = !persistent && Build.VERSION.SDK_INT >= 30
        val shown = all.filter { e ->
            val picked = sel.contains(e.pkg)
            (!selectable || mode != Prefs.PICKER_SELECTED || picked) &&
                (!selectable || mode != Prefs.PICKER_UNSELECTED || !picked) &&
                (q.isEmpty() || e.searchKey.contains(q))
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            stringResource(
                                if (persistent) R.string.ui_picker_persistent_title else R.string.ui_picker_filter_title,
                            ),
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { finish() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back))
                        }
                    },
                )
            },
        ) { pad ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(pad),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    placeholder = { Text(stringResource(R.string.ui_picker_search)) },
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
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
                if (selectable) Row(
                    Modifier.padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for ((value, label) in listOf(
                        Prefs.PICKER_ALL to R.string.ui_picker_all,
                        Prefs.PICKER_SELECTED to R.string.ui_picker_sel,
                        Prefs.PICKER_UNSELECTED to R.string.ui_picker_unsel,
                    )) {
                        FilterChip(
                            selected = mode == value,
                            onClick = {
                                mode = value
                                Prefs.get(this@AppPickerActivity).edit().putString(Prefs.PICKER_FILTER, value).apply()
                            },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
                if (selectable) Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.ui_picker_count, all.count { sel.contains(it.pkg) }, all.size),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        for (e in shown) if (!selected.contains(e.pkg)) selected.add(e.pkg)
                        persist()
                        reeval()
                    }) { Text(stringResource(R.string.ui_picker_select_all)) }
                    TextButton(onClick = {
                        val drop = shown.map { it.pkg }.toSet()
                        selected.removeAll { drop.contains(it) }
                        persist()
                        reeval()
                    }) { Text(stringResource(R.string.ui_picker_clear)) }
                }
                SmallCaption(
                    stringResource(
                        when {
                            persistent -> R.string.ui_picker_persistent_sum
                            canStar -> R.string.ui_picker_hint_star
                            else -> R.string.ui_picker_hint
                        },
                    ),
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )

                when {
                    !loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    shown.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.ui_picker_empty))
                    }
                    else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                        items(shown, key = { it.pkg }) { e ->
                            val picked = sel.contains(e.pkg)
                            colorTick
                            val star = canStar && starred.contains(e.pkg)
                            val override = Prefs.appColor(this@AppPickerActivity, e.pkg)
                            ListItem(
                                modifier = Modifier.combinedClickable(
                                    onClick = {
                                        if (selectable) {
                                            if (picked) selected.remove(e.pkg) else selected.add(e.pkg)
                                            persist()
                                        } else {
                                            colorFor = e.pkg
                                        }
                                    },
                                    onLongClick = { colorFor = e.pkg },
                                ),
                                leadingContent = { AppIcon(e.pkg, 40.dp) },
                                headlineContent = { Text(e.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = {
                                    Text(
                                        if (star) stringResource(R.string.ui_priority_only) else e.pkg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                trailingContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (override != android.graphics.Color.TRANSPARENT) {
                                            Box(
                                                Modifier
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(override)),
                                            )
                                            Spacer(Modifier.width(8.dp))
                                        }
                                        // an app that is not picked shows nothing at all
                                        if (canStar && (picked || !selectable)) {
                                            IconToggleButton(
                                                checked = star,
                                                onCheckedChange = { togglePriorityOnly(e.pkg) },
                                            ) {
                                                Icon(
                                                    if (star) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                                    stringResource(R.string.ui_priority_only),
                                                )
                                            }
                                        }
                                        if (selectable) Checkbox(checked = picked, onCheckedChange = null)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        val pkg = colorFor
        if (pkg != null) {
            AppColorDialog(
                label = all.firstOrNull { it.pkg == pkg }?.label ?: pkg,
                current = Prefs.appColor(this, pkg),
                onPick = {
                    Prefs.setAppColor(this, pkg, it)
                    colorTick++
                    colorFor = null
                    reeval()
                },
                onDismiss = { colorFor = null },
            )
        }
    }

    companion object {
        /** Launch with this extra to pick the always-allow list instead of the filter. */
        const val EXTRA_MODE = "mode"
        const val MODE_PERSISTENT = "persistent"
    }
}
