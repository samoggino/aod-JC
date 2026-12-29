package com.zoffcc.applications.aod

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

// ---- theme ---------------------------------------------------------------------

private val FallbackDark: ColorScheme = darkColorScheme(
    primary = Color(0xFF4DD8EC),
    onPrimary = Color(0xFF00363D),
    primaryContainer = Color(0xFF004F58),
    onPrimaryContainer = Color(0xFF97F0FF),
    secondary = Color(0xFFB1CBD0),
    secondaryContainer = Color(0xFF334B4F),
    onSecondaryContainer = Color(0xFFCDE7EC),
    tertiary = Color(0xFFBAC6EA),
    tertiaryContainer = Color(0xFF3B4664),
    background = Color(0xFF0E1415),
    surface = Color(0xFF0E1415),
)

private val FallbackLight: ColorScheme = lightColorScheme(
    primary = Color(0xFF006874),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF97F0FF),
    onPrimaryContainer = Color(0xFF001F24),
    secondary = Color(0xFF4A6267),
    secondaryContainer = Color(0xFFCDE7EC),
    tertiary = Color(0xFF525E7D),
)

/** Material You colors from the wallpaper where the phone has them (Android 12+). */
@Composable
fun AodTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> FallbackDark
        else -> FallbackLight
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

// ---- layout blocks -----------------------------------------------------------

/** A titled card that holds a few related settings. */
@Composable
fun SettingsGroup(
    title: String?,
    modifier: Modifier = Modifier,
    note: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (title != null) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, bottom = 8.dp, top = 4.dp),
            )
        }
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(vertical = 6.dp)) { content() }
        }
        if (note != null) {
            Text(
                note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
        }
    }
}

@Composable
fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    )
}

/** Text of the setting a search result pointed at, or null. */
val LocalHighlight = compositionLocalOf<String?> { null }

/**
 * After a search, the row whose title or summary is the hit scrolls into
 * view and pulses twice (like Pixel's settings search).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.searchHighlight(vararg texts: String?): Modifier {
    val target = LocalHighlight.current
    val hit = !target.isNullOrEmpty() &&
        texts.any { it != null && it.startsWith(target, ignoreCase = true) }
    val requester = remember { BringIntoViewRequester() }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(hit, target) {
        if (!hit) return@LaunchedEffect
        kotlinx.coroutines.delay(400)
        requester.bringIntoView()
        repeat(2) {
            alpha.animateTo(0.30f, tween(300))
            alpha.animateTo(0.08f, tween(400))
        }
        alpha.animateTo(0f, tween(700))
    }
    val color = MaterialTheme.colorScheme.primary
    return this
        .bringIntoViewRequester(requester)
        .background(color.copy(alpha = alpha.value))
}

private val rowColors
    @Composable get() = ListItemDefaults.colors(containerColor = Color.Transparent)

@Composable
fun SwitchRow(
    title: String,
    summary: String? = null,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    ListItem(
        colors = rowColors,
        modifier = Modifier.searchHighlight(title, summary).selectable(
            selected = checked,
            enabled = enabled,
            role = Role.Switch,
            onClick = { onChange(!checked) },
        ),
        leadingContent = icon?.let { { Icon(it, contentDescription = null) } },
        headlineContent = { Text(title) },
        supportingContent = summary?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
    )
}

/** One choice out of a few; a value can carry its own short explanation. */
class Choice(val value: String, val label: String, val summary: String? = null)

@Composable
fun ChoiceRow(
    title: String,
    choices: List<Choice>,
    selected: String,
    onSelect: (String) -> Unit,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val current = choices.firstOrNull { it.value == selected } ?: choices.first()
    ListItem(
        colors = rowColors,
        modifier = Modifier.searchHighlight(title, *choices.flatMap { listOf(it.label, it.summary) }.toTypedArray()).clickable(enabled = enabled) { open = true },
        leadingContent = icon?.let { { Icon(it, contentDescription = null) } },
        headlineContent = { Text(title) },
        supportingContent = {
            Text(current.label, color = MaterialTheme.colorScheme.primary)
        },
    )
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    for (c in choices) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .selectable(
                                    selected = c.value == selected,
                                    role = Role.RadioButton,
                                    onClick = {
                                        onSelect(c.value)
                                        open = false
                                    },
                                )
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = c.value == selected, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(c.label, style = MaterialTheme.typography.bodyLarge)
                                if (c.summary != null) {
                                    Text(
                                        c.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) { Text(stringResource(R.string.ui_cancel)) }
            },
        )
    }
}

/**
 * A slider bound to one stored setting, over [count] positions (0 until
 * count); [valueAt] and [positionOf] map a position to the stored value and
 * back. Few positions snap visibly; long ranges slide freely and round.
 *
 * Moving it only tries the value out in the previews. Its confirm button
 * saves; its reset goes back to the default, to be confirmed like any other
 * value.
 *
 * @param sketch for a slider that moves something: arrows show what and how
 */
@Composable
fun PrefSlider(
    store: PrefStore,
    key: String,
    count: Int,
    valueAt: (Int) -> Int,
    positionOf: (Int) -> Int,
    label: @Composable (Int) -> String,
    summary: String? = null,
    enabled: Boolean = true,
    startLabel: String? = null,
    endLabel: String? = null,
    sketch: Sketch? = null,
    onChanged: (() -> Unit)? = null,
) {
    val last = (count - 1).coerceAtLeast(1)
    val pending = store.trials.containsKey(key)
    val value = store.shown.int(key).also { store.tick }
    val position = positionOf(value).coerceIn(0, last)
    val def = SettingsSchema.defInt(key)
    val text = label(value)
    Column(Modifier.searchHighlight(text, summary).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = when {
                        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        pending -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                )
                if (summary != null) {
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Slider(
                    value = position.toFloat(),
                    onValueChange = { v ->
                        val p = v.roundToInt().coerceIn(0, last)
                        if (p != position) store.tryOut(key, valueAt(p))
                    },
                    valueRange = 0f..last.toFloat(),
                    steps = if (count in 3..13) count - 2 else 0,
                    enabled = enabled,
                )
                if (startLabel != null && endLabel != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(startLabel, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(endLabel, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (sketch != null) {
                Spacer(Modifier.width(12.dp))
                SketchView(sketch, enabled)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { store.tryOut(key, def) }, enabled = enabled && value != def) {
                Icon(Icons.Outlined.RestartAlt, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ui_slider_reset))
            }
            Button(
                onClick = {
                    store.confirm(key)
                    onChanged?.invoke()
                },
                enabled = enabled && pending,
            ) {
                Icon(Icons.Outlined.Check, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ui_slider_confirm))
            }
        }
    }
}

/** Plain integer range slider bound to one stored setting. */
@Composable
fun IntPrefSlider(
    store: PrefStore,
    key: String,
    min: Int,
    max: Int,
    label: @Composable (Int) -> String,
    step: Int = 1,
    summary: String? = null,
    enabled: Boolean = true,
    sketch: Sketch? = null,
    onChanged: (() -> Unit)? = null,
) = PrefSlider(
    store, key,
    count = (max - min) / step + 1,
    valueAt = { min + it * step },
    positionOf = { (it.coerceIn(min, max) - min) / step },
    label = label,
    summary = summary,
    enabled = enabled,
    sketch = sketch,
    onChanged = onChanged,
)

@Composable
fun PrefSwitch(
    store: PrefStore,
    key: String,
    title: String,
    summary: String? = null,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onChanged: (() -> Unit)? = null,
) {
    val live = LocalNotifs.current
    SwitchRow(
        title = title,
        summary = summary,
        checked = store.bool(key),
        onChange = {
            keepPlaces(store, live, key) { store.set(key, it) }
            onChanged?.invoke()
        },
        enabled = enabled,
        icon = icon,
    )
}

@Composable
fun PrefChoice(
    store: PrefStore,
    key: String,
    title: String,
    choices: List<Choice>,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onChanged: (() -> Unit)? = null,
) {
    val live = LocalNotifs.current
    ChoiceRow(
        title = title,
        choices = choices,
        selected = store.string(key),
        onSelect = {
            keepPlaces(store, live, key) { store.set(key, it) }
            onChanged?.invoke()
        },
        enabled = enabled,
        icon = icon,
    )
}

@Composable
fun ActionRow(
    title: String,
    summary: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    ListItem(
        colors = rowColors,
        modifier = Modifier.searchHighlight(title, summary).clickable(enabled = enabled, onClick = onClick),
        leadingContent = icon?.let {
            {
                Icon(
                    it, contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                )
            }
        },
        headlineContent = {
            Text(
                title,
                color = if (enabled) Color.Unspecified
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            )
        },
        supportingContent = summary?.let { { Text(it) } },
        trailingContent = trailing,
    )
}

@Composable
fun NoteRow(text: String, icon: ImageVector = Icons.Outlined.Info) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---- colors --------------------------------------------------------------------

@Composable
fun ColorDot(
    color: Int,
    selected: Boolean,
    size: Dp = 40.dp,
    description: String? = null,
    onClick: () -> Unit,
) {
    val ring = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .border(BorderStroke(if (selected) 3.dp else 1.dp, ring), CircleShape)
            .padding(if (selected) 5.dp else 2.dp)
            .clip(CircleShape)
            .background(Color(color))
            .clickable(onClickLabel = description, onClick = onClick),
    )
}

/** Per-app light color: automatic, or one of the presets. */
@Composable
fun AppColorDialog(label: String, current: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ui_color_for, label)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedButton(
                    onClick = { onPick(android.graphics.Color.TRANSPARENT) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.ui_color_auto)) }
                val presets = ColorDialogs.PRESET_COLORS.toList()
                for (row in presets.chunked(4)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (c in row) {
                            ColorDot(c, selected = c == current, size = 48.dp) { onPick(c) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_cancel)) }
        },
    )
}

// ---- app icons -----------------------------------------------------------------

/** Small cache of launcher icons for the settings screens (not the AOD's cache). */
object UiIcons {
    private val cache = LruCache<String, ImageBitmap>(160)

    fun load(c: Context, pkg: String, px: Int): ImageBitmap? {
        val k = "$pkg@$px"
        cache.get(k)?.let { return it }
        return try {
            val d = c.packageManager.getApplicationIcon(AppLookup.find(c, pkg))
            val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val cv = Canvas(b)
            d.setBounds(0, 0, px, px)
            d.draw(cv)
            val img = b.asImageBitmap()
            cache.put(k, img)
            img
        } catch (e: Exception) {
            null
        }
    }
}

@Composable
fun AppIcon(
    pkg: String,
    size: Dp,
    modifier: Modifier = Modifier,
    tint: androidx.compose.ui.graphics.ColorFilter? = null,
) {
    val ctx = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }.coerceAtLeast(8)
    val img by produceState<ImageBitmap?>(initialValue = null, pkg, px) {
        value = withContext(Dispatchers.IO) { UiIcons.load(ctx, pkg, px) }
    }
    val bmp = img
    if (bmp != null) {
        Image(bmp, contentDescription = null, colorFilter = tint, modifier = modifier.size(size))
    } else {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = modifier.size(size)) {}
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 20.dp, bottom = 4.dp),
    )
}

@Composable
fun SmallCaption(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))
