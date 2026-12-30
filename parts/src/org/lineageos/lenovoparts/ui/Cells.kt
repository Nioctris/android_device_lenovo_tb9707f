/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.settingslib.spa.framework.theme.settingsBackground
import kotlin.math.ceil

/*
 * The building blocks of all pages. They follow the look of the system
 * settings (groups of cells on surfaceBright, 2 dp apart), but are denser, so
 * that a page fits one screen.
 */

private const val DISABLED_ALPHA = 0.38f
private val GROUP_SHAPE = RoundedCornerShape(20.dp)
private val CELL_SHAPE = RoundedCornerShape(4.dp)
private val GAP = 2.dp

/** The theme's font in the given size; digits are equally wide and do not jump. */
@Composable
fun partsText(size: Int, weight: Int = 400): TextStyle = MaterialTheme.typography.bodyMedium.copy(
    fontSize = size.sp,
    lineHeight = (size * 1.3f).sp,
    fontWeight = FontWeight(weight),
    letterSpacing = 0.sp,
    fontFeatureSettings = "tnum",
)

@Composable
fun TitleText(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = partsText(17, 500), color = MaterialTheme.colorScheme.onSurface)

@Composable
fun DetailText(text: String, modifier: Modifier = Modifier, size: Int = 14) =
    Text(text, modifier, style = partsText(size),
        color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun Group(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column {
        if (title != null) {
            Text(
                title,
                Modifier.padding(start = 4.dp, top = 6.dp, bottom = 8.dp).semantics { heading() },
                style = partsText(15, 600),
                color = accentText(),
            )
        }
        Column(
            Modifier.snowDrift().fillMaxWidth().clip(GROUP_SHAPE)
                // No snow between the cells.
                .background(MaterialTheme.colorScheme.settingsBackground),
            verticalArrangement = Arrangement.spacedBy(GAP),
            content = content,
        )
    }
}

/** [action] makes the whole cell react to a touch, e.g. a clickable. */
@Composable
fun Cell(
    modifier: Modifier = Modifier,
    action: Modifier = Modifier,
    vertical: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth()
            .clip(CELL_SHAPE)
            .background(MaterialTheme.colorScheme.surfaceBright)
            .then(action)
            .padding(horizontal = 16.dp, vertical = vertical),
        content = content,
    )
}

/** A title with an optional summary and something at the end of the line. */
@Composable
fun Item(
    title: String,
    summary: String? = null,
    enabled: Boolean = true,
    action: Modifier = Modifier,
    icon: Int? = null,
    highlight: Boolean = false,
    start: @Composable RowScope.() -> Unit = {},
    end: @Composable RowScope.() -> Unit = {},
) {
    val fill by animateColorAsState(
        if (highlight) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceBright, label = "cell")
    Cell(action = Modifier.background(fill).then(action), vertical = 0.dp) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            start()
            if (icon != null) {
                Icon(painterResource(icon), contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = if (highlight) accentText()
                        else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(
                Modifier.weight(1f).padding(vertical = 9.dp)
                    .alpha(if (enabled) 1f else DISABLED_ALPHA)
            ) {
                TitleText(title)
                if (!summary.isNullOrEmpty()) DetailText(summary)
            }
            end()
        }
    }
}

@Composable
fun ClickItem(
    title: String,
    summary: String? = null,
    enabled: Boolean = true,
    icon: Int? = null,
    onClick: () -> Unit,
    end: @Composable RowScope.() -> Unit = {},
) = Item(title, summary, enabled,
    Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick), icon, end = end)

/** The switch says its state by the thumb icon too, not by color only. */
@Composable
fun PartsSwitch(checked: Boolean, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    // The default of a disabled, checked switch nearly melts into the cell.
    val switchColors = SwitchDefaults.colors(
        disabledCheckedTrackColor = lerp(colors.surfaceBright, colors.primary, 0.45f),
        disabledCheckedThumbColor = colors.surfaceBright,
        disabledCheckedIconColor = colors.onSurface)
    Switch(checked, onCheckedChange = null, enabled = enabled, colors = switchColors,
        thumbContent = {
        Icon(if (checked) Icons.Filled.Check else Icons.Filled.Close, contentDescription = null,
            modifier = Modifier.size(16.dp))
    })
}

/** [beforeSwitch] is drawn between the text and the switch. */
@Composable
fun SwitchItem(
    title: String,
    checked: Boolean,
    summary: String? = null,
    enabled: Boolean = true,
    start: @Composable RowScope.() -> Unit = {},
    beforeSwitch: @Composable RowScope.() -> Unit = {},
    onChange: (Boolean) -> Unit,
) {
    Item(title, summary, enabled, Modifier.toggleable(checked, enabled = enabled,
        role = Role.Switch, onValueChange = onChange), start = start) {
        beforeSwitch()
        PartsSwitch(checked, enabled)
    }
}

@Composable
fun RadioItem(
    title: String,
    selected: Boolean,
    summary: String? = null,
    icon: Int? = null,
    end: @Composable RowScope.() -> Unit = {},
    onSelect: () -> Unit,
) {
    Item(title, summary, icon = icon, highlight = selected,
        action = Modifier.selectable(selected, role = Role.RadioButton, onClick = onSelect)) {
        end()
        RadioButton(selected, onClick = null)
    }
}

/** A title over a row of connected buttons, one of which is selected. */
@Composable
fun PickItem(
    title: String,
    labels: List<String>,
    selected: Int,
    enabled: Boolean = true,
    detail: String? = null,
    columns: Int = labels.size,
    icons: List<Int>? = null,
    onSelect: (Int) -> Unit,
) {
    Cell(vertical = 12.dp) {
        Row(
            Modifier.padding(bottom = 9.dp).alpha(if (enabled) 1f else DISABLED_ALPHA),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TitleText(title, Modifier.weight(1f))
            if (detail != null) DetailText(detail, Modifier.padding(start = 12.dp))
        }
        Segmented(labels, selected, enabled, columns = columns, icons = icons, onSelect = onSelect)
    }
}

private val CHECK_SIZE = 18.dp
private val CHECK_GAP = 5.dp
private val SEGMENT_PADDING = 8.dp
/** At the sides of a label with its icon above. */
private val TIGHT_PADDING = 5.dp

/**
 * Connected buttons, [columns] in a row. Labels are never cut: if they do not
 * fit (long words, a large font), the buttons take more rows.
 */
@Composable
fun Segmented(
    labels: List<String>,
    selected: Int,
    enabled: Boolean = true,
    height: Dp = 48.dp,
    container: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    columns: Int = labels.size,
    /** Shown instead of the check mark; the selected button is still a pill. */
    icons: List<Int>? = null,
    onSelect: (Int) -> Unit,
) {
    val style = partsText(15, 500)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(
        Modifier.fillMaxWidth().alpha(if (enabled) 1f else DISABLED_ALPHA)) {
        // Every button keeps room for the check mark, so a selection moves nothing.
        val needed = labels.map {
            with(density) { ceil(measurer.measure(it, style).size.width.toDp().value) } +
                (CHECK_SIZE + CHECK_GAP + SEGMENT_PADDING * 2).value
        }
        var perRow = columns
        while (perRow > 1 && needed.chunked(perRow).any {
                it.sum() + GAP.value * (it.size - 1) > maxWidth.value }) {
            perRow = if (perRow <= 3) 1 else (perRow + 1) / 2
        }
        if (icons != null && perRow < columns && columns == labels.size) {
            // Icons over the labels still fit in one row where icons beside them do not.
            for (size in intArrayOf(15, 14, 13)) {
                val small = partsText(size, 500)
                val widths = labels.map {
                    with(density) { ceil(measurer.measure(it, small).size.width.toDp().value) } +
                        2 * TIGHT_PADDING.value
                }
                val gaps = GAP.value * (labels.size - 1)
                if (widths.sum() + gaps > maxWidth.value) continue
                val even = widths.max() * labels.size + gaps <= maxWidth.value
                Row(
                    Modifier.selectableGroup().fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(GAP),
                ) {
                    for (i in labels.indices) {
                        Segment(labels[i], icons[i], i == selected, enabled, small, container,
                            first = i == 0, last = i == labels.lastIndex,
                            Modifier.weight(if (even) 1f else widths[i])
                                .heightIn(min = height + 8.dp).fillMaxHeight(),
                            stacked = true,
                        ) { onSelect(i) }
                    }
                }
                return@BoxWithConstraints
            }
        }
        val equal = needed.max() * perRow + GAP.value * (perRow - 1) <= maxWidth.value
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (row in labels.indices.chunked(perRow)) {
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(GAP),
                ) {
                    for (i in row) {
                        Segment(labels[i], icons?.get(i), i == selected, enabled, style, container,
                            first = i == row.first(), last = i == row.last(),
                            Modifier.weight(if (equal) 1f else needed[i])
                                .heightIn(min = height).fillMaxHeight(),
                        ) { onSelect(i) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Segment(
    label: String,
    icon: Int?,
    selected: Boolean,
    enabled: Boolean,
    style: TextStyle,
    container: Color,
    first: Boolean,
    last: Boolean,
    modifier: Modifier,
    /** The icon above the label. */
    stacked: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (selected) colors.primary else container, label = "fill")
    val start by animateDpAsState(if (selected || first) 24.dp else 6.dp, label = "start")
    val end by animateDpAsState(if (selected || last) 24.dp else 6.dp, label = "end")
    val content = if (selected) colors.onPrimary else colors.onSurface
    val button = modifier
        .clip(RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end,
            bottomEnd = end))
        .background(fill)
        .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
    if (stacked && icon != null) {
        Column(button, verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(icon), contentDescription = null,
                modifier = Modifier.size(22.dp), tint = content)
            Text(label, Modifier.padding(top = 2.dp), style = style, color = content,
                maxLines = 1)
        }
        return
    }
    Row(
        button.padding(horizontal = SEGMENT_PADDING),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null,
                modifier = Modifier.size(CHECK_SIZE), tint = content)
            Spacer(Modifier.width(CHECK_GAP))
        } else if (selected) {
            Icon(Icons.Filled.Check, contentDescription = null,
                modifier = Modifier.size(CHECK_SIZE), tint = content)
            Spacer(Modifier.width(CHECK_GAP))
        }
        Text(label, style = style, color = content, textAlign = TextAlign.Center)
    }
}

/**
 * [level] from 0 to 1 adds a thin bar in [color], a color resource. With a
 * [reading] or a [detailReading] the number in that text glides to a new value.
 */
data class Fact(
    val label: String,
    val value: String,
    val detail: String? = null,
    val level: Float? = null,
    val color: Int = 0,
    val reading: Reading? = null,
    val detailReading: Reading? = null,
)

/** A thin bar filled up to [level]. */
@Composable
fun LevelBar(level: Float, color: Color, modifier: Modifier = Modifier) {
    val shown = rememberGlide(level.coerceIn(0f, 1f))
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    Canvas(modifier.height(5.dp)) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = radius)
        drawRoundRect(color, size = Size((size.width * shown.value).coerceAtLeast(size.height),
            size.height), cornerRadius = radius)
    }
}

/**
 * Tells [content] whether it has [width] to itself, as wide as text of the normal size
 * needs: a small window and a large font both leave less.
 */
@Composable
fun FitWidth(width: Dp, content: @Composable (fits: Boolean) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        content(maxWidth / LocalDensity.current.fontScale >= width)
    }
}

/** Read-only values in cells of a [Group], three in a row where they fit. */
@Composable
fun Facts(facts: List<Fact>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth / LocalDensity.current.fontScale >= 400.dp) 3 else 2
        Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
            for (row in facts.chunked(columns)) {
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(GAP),
                ) {
                    val last = row.singleOrNull()
                    if (last != null && columns == 2 && last.reading == null &&
                            last.detailReading == null &&
                            this@BoxWithConstraints.maxWidth / LocalDensity.current.fontScale >=
                            300.dp) {
                        WideFact(last, Modifier.weight(1f))
                    } else for (fact in row) {
                        Cell(Modifier.weight(1f).fillMaxHeight()
                            .semantics(mergeDescendants = true) {}, vertical = 12.dp) {
                            Text(fact.label, style = partsText(14), maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val value = Modifier.padding(vertical = 1.dp)
                            val style = partsText(20, 500)
                            val color = MaterialTheme.colorScheme.onSurface
                            if (fact.reading != null) {
                                ReadingText(fact.reading, style, color, value)
                            } else {
                                Text(fact.value, value, style = style, color = color)
                            }
                            if (fact.level != null) {
                                LevelBar(fact.level, colorResource(fact.color),
                                    Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 4.dp))
                            }
                            if (fact.detailReading != null) {
                                ReadingText(fact.detailReading, partsText(13),
                                    MaterialTheme.colorScheme.onSurfaceVariant)
                            } else if (fact.detail != null) {
                                DetailText(fact.detail, size = 13)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A fact with a row to itself: the detail, or the value without one, goes to the right. */
@Composable
private fun WideFact(fact: Fact, modifier: Modifier) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val value = @Composable {
        Text(fact.value, style = partsText(20, 500), color = MaterialTheme.colorScheme.onSurface)
    }
    Cell(modifier.semantics(mergeDescendants = true) {}, vertical = 12.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(fact.label, style = partsText(14), color = quiet)
                if (fact.detail != null) value()
            }
            if (fact.detail == null) value()
            else Text(fact.detail, style = partsText(13), color = quiet, textAlign = TextAlign.End)
        }
        if (fact.level != null) {
            LevelBar(fact.level, colorResource(fact.color),
                Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 2.dp))
        }
    }
}

@Composable
fun Hint(text: String) {
    Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
        DetailText(text, Modifier.weight(1f))
    }
}
