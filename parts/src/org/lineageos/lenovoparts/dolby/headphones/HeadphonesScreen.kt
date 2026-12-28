/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.dolby.headphones

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.android.settingslib.spa.framework.compose.LocalNavController
import com.android.settingslib.spa.framework.compose.NavControllerWrapper
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.dolby.DolbyController
import org.lineageos.lenovoparts.dolby.geq.ui.smoothCurve
import org.lineageos.lenovoparts.ui.Cell
import org.lineageos.lenovoparts.ui.DetailText
import org.lineageos.lenovoparts.ui.Group
import org.lineageos.lenovoparts.ui.Hint
import org.lineageos.lenovoparts.ui.Item
import org.lineageos.lenovoparts.ui.PartsScaffold
import org.lineageos.lenovoparts.ui.PartsSwitch
import org.lineageos.lenovoparts.ui.SwitchItem
import org.lineageos.lenovoparts.ui.accentText
import org.lineageos.lenovoparts.ui.partsText
import org.lineageos.lenovoparts.ui.snowDrift

private const val TAG = "HeadphonesScreen"
/** More than any GraphicEQ.txt has. */
private const val MAX_FILE_SIZE = 256 * 1024

/** The correction of each pair of headphones, and the list of models to choose one from. */
@Composable
fun HeadphonesPages(onClose: () -> Unit) {
    // The key of the headphones that get a model; null on the main page.
    var choosing by rememberSaveable { mutableStateOf<String?>(null) }
    // The headphones on the main page; null for the connected ones.
    var shown by rememberSaveable { mutableStateOf<String?>(null) }
    val nav = object : NavControllerWrapper {
        override fun navigate(route: String, popUpCurrent: Boolean) {}

        override fun navigateBack() {
            if (choosing != null) choosing = null else onClose()
        }
    }
    BackHandler(enabled = choosing != null) { choosing = null }
    CompositionLocalProvider(LocalNavController provides nav) {
        val key = choosing
        if (key == null) {
            HeadphonesScreen(shown, onShow = { shown = it }, onChoose = { choosing = it })
        } else {
            ModelScreen(key, onDone = { choosing = null })
        }
    }
}

/** The headphones with the key [shown], or the connected ones, and all others under them. */
@Composable
fun HeadphonesScreen(
    shown: String?,
    onShow: (String) -> Unit,
    onChoose: (String) -> Unit,
) {
    val context = LocalContext.current
    val controller = remember { DolbyController.getInstance(context) }
    val store = controller.headphoneStore
    // Counts the changes; everything below is read again after one.
    var change by remember { mutableIntStateOf(0) }
    OnAudioDevices { change++ }
    val connected = remember(change) { controller.currentHeadphones() }
    val saved = remember(change) { store.all }
    val enabled = remember(change) { store.enabled }
    val pairs = remember(change) {
        listOfNotNull(connected) + saved.keys.filter { it.key != connected?.key }
    }
    val pair = pairs.firstOrNull { it.key == shown } ?: pairs.firstOrNull()
    val apply = {
        controller.applyOutput()
        change++
    }
    val import = rememberImport { curve ->
        if (pair != null) {
            store.setCurve(pair, curve)
            apply()
        }
    }

    PartsScaffold(stringResource(R.string.hp_title)) {
        MainSwitch(enabled) {
            store.enabled = it
            apply()
        }
        if (!remember(change) { controller.dsOn && !controller.bypassed }) Hint(stringResource(R.string.hp_dolby_off))
        if (pair == null) {
            Group {
                Item(stringResource(R.string.hp_empty), stringResource(R.string.hp_empty_summary),
                    icon = R.drawable.ic_bluetooth_audio)
            }
            return@PartsScaffold
        }
        val curve = saved.entries.firstOrNull { it.key.key == pair.key }?.value
        Group {
            Cell(vertical = 12.dp) {
                Row(Modifier.padding(bottom = 10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(curve?.model ?: stringResource(R.string.hp_off),
                            style = partsText(20, 500),
                            color = MaterialTheme.colorScheme.onSurface)
                        DetailText(listOfNotNull(
                            stringResource(if (pair == connected) R.string.hp_connected
                                else R.string.hp_not_connected),
                            curve?.let {
                                if (it.source.isEmpty()) stringResource(R.string.hp_from_file)
                                else stringResource(R.string.hp_measured_by, it.source)
                            },
                        ).joinToString(" · "))
                    }
                    DetailText(stringResource(R.string.eq_unit))
                }
                CurveChart(curve?.gains ?: List(DOLBY_BANDS.size) { 0 },
                    Modifier.alpha(if (enabled) 1f else 0.38f))
            }
            Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(2.dp)) {
                Action(rememberVectorPainter(Icons.Filled.Search),
                    stringResource(R.string.hp_choose), Modifier.weight(1f)) {
                    onChoose(pair.key)
                }
                Action(painterResource(R.drawable.ic_file_open),
                    stringResource(R.string.hp_import), Modifier.weight(1f), import)
            }
            if (curve != null) {
                Item(stringResource(R.string.hp_headroom),
                    stringResource(R.string.hp_headroom_summary), enabled) {
                    Text(gainText(-curve.headroom) + "\u00a0" + stringResource(R.string.eq_unit),
                        style = partsText(20, 500), color = accentText())
                }
            }
            SwitchItem(stringResource(R.string.hp_clean), remember(change) { store.clean },
                stringResource(R.string.hp_clean_summary), enabled) {
                store.clean = it
                apply()
            }
        }
        Group(stringResource(R.string.hp_mine)) {
            for (other in pairs) {
                val its = saved.entries.firstOrNull { it.key.key == other.key }?.value
                Item(pairName(other), its?.model ?: stringResource(R.string.hp_off),
                    icon = if (other.wired) R.drawable.ic_cable
                        else R.drawable.ic_bluetooth_audio,
                    highlight = other == pair,
                    action = Modifier.selectable(other == pair, role = Role.RadioButton) {
                        onShow(other.key)
                    }) {
                    MiniCurve(its?.gains ?: List(DOLBY_BANDS.size) { 0 },
                        if (other == pair) accentText()
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        Modifier.size(120.dp, 36.dp))
                }
            }
        }
        Hint(stringResource(R.string.hp_hint))
    }
}

@Composable
private fun pairName(pair: Headphones) = pair.name.ifEmpty {
    stringResource(if (pair.wired) R.string.hp_wired else R.string.hp_unnamed)
}

@Composable
private fun OnAudioDevices(onChange: () -> Unit) {
    val context = LocalContext.current
    DisposableEffect(context) {
        val audio = context.getSystemService(AudioManager::class.java)!!
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<AudioDeviceInfo>) = onChange()
            override fun onAudioDevicesRemoved(removed: Array<AudioDeviceInfo>) = onChange()
        }
        audio.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        onDispose { audio.unregisterAudioDeviceCallback(callback) }
    }
}

/** Lets the user pick a GraphicEQ.txt; [onCurve] gets what is in it. */
@Composable
internal fun rememberImport(onCurve: (HeadphoneCurve) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it == null) return@rememberLauncherForActivityResult
        scope.launch {
            val curve = withContext(Dispatchers.IO) { readCurve(context, it) }
            if (curve != null) onCurve(curve)
            else Toast.makeText(context, R.string.hp_import_failed, Toast.LENGTH_LONG).show()
        }
    }
    // Some file managers do not know that a .txt is text.
    return { launcher.launch(arrayOf("text/plain", "application/octet-stream")) }
}

private fun readCurve(context: Context, uri: Uri): HeadphoneCurve? = try {
    val name = context.contentResolver
        .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }
        .orEmpty().removeSuffix(".txt").removeSuffix("GraphicEQ").trim(' ', '-', '_')
    val text = context.contentResolver.openInputStream(uri)?.use {
        String(it.readNBytes(MAX_FILE_SIZE))
    }
    text?.let { HeadphoneCurve.fromGraphicEq(name.ifEmpty { "GraphicEQ" }, it) }
} catch (e: Exception) {
    // The provider of the file is another app and may fail in any way.
    Log.w(TAG, "Cannot read $uri", e)
    null
}

@Composable
private fun MainSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.snowDrift(corner = 40.dp).fillMaxWidth().clip(CircleShape)
            .background(if (checked) colors.primaryContainer else colors.surfaceBright)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 68.dp)
            .padding(start = 24.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.hp_correction), Modifier.weight(1f),
            style = partsText(19, 500),
            color = if (checked) colors.onPrimaryContainer else colors.onSurface)
        PartsSwitch(checked)
    }
}

@Composable
private fun Action(icon: Painter, label: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(colors.surfaceBright)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp),
            tint = colors.primary)
        Text(label, style = partsText(15, 500), color = colors.primary)
    }
}

private fun gainText(tenths: Int) =
    if (tenths == 0) "0" else "%+.1f".format(tenths / 10f).replace('-', '\u2212')

/** Where [freq] is between the first and the last frequency of a chart, 0 to 1. */
private fun position(freq: Float, first: Float = 40f, last: Float = 20000f) =
    ln(freq / first) / ln(last / first)

/** The correction over the frequencies. */
@Composable
private fun CurveChart(gains: List<Int>, modifier: Modifier) {
    val color = accentText()
    val grid = MaterialTheme.colorScheme.outlineVariant
    val style = partsText(13).copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    // 10 dB either way fit nearly every model; the others get a wider scale.
    val span = maxOf(10, ceil(gains.maxOf { abs(it) } / 50f).toInt() * 5)
    Canvas(modifier.fillMaxWidth().height(270.dp)) {
        val left = 38.dp.toPx()
        val right = 12.dp.toPx()
        val top = 10.dp.toPx()
        val bottom = size.height - 30.dp.toPx()
        fun x(freq: Float) = left + (size.width - left - right) * position(freq)
        fun y(db: Float) = (top + bottom) / 2 - (bottom - top) / 2 * db / span
        for (db in listOf(-span, -span / 2, 0, span / 2, span)) {
            drawLine(if (db == 0) grid else grid.copy(alpha = 0.5f), Offset(left, y(db.toFloat())),
                Offset(size.width, y(db.toFloat())), (if (db == 0) 2 else 1).dp.toPx())
            val text = measurer.measure(
                if (db == 0) "0" else "%+d".format(db).replace('-', '\u2212'), style)
            drawText(text, topLeft = Offset(left - 8.dp.toPx() - text.size.width,
                y(db.toFloat()) - text.size.height / 2))
        }
        for (freq in listOf(50, 100, 200, 500, 1000, 2000, 5000, 10000)) {
            val at = x(freq.toFloat())
            drawLine(grid.copy(alpha = 0.4f), Offset(at, top), Offset(at, bottom), 1.dp.toPx())
            val text = measurer.measure(if (freq >= 1000) "${freq / 1000}k" else "$freq", style)
            drawText(text, topLeft = Offset(at - text.size.width / 2,
                size.height - text.size.height))
        }
        val points = gains.mapIndexed { i, g -> Offset(x(DOLBY_BANDS[i].toFloat()), y(g / 10f)) }
        val line = smoothCurve(points)
        val area = Path().apply {
            addPath(line)
            lineTo(points.last().x, y(0f))
            lineTo(points.first().x, y(0f))
            close()
        }
        drawPath(area, color.copy(alpha = 0.2f))
        drawPath(line, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        for (p in points) drawCircle(color, 4.dp.toPx(), p)
    }
}

/** The shape of a correction beside its name. */
@Composable
fun MiniCurve(gains: List<Int>, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val inset = 2.dp.toPx()
        val half = size.height / 2
        val span = maxOf(100, gains.maxOf { abs(it) })
        val points = gains.mapIndexed { i, g ->
            Offset(inset + (size.width - 2 * inset) * position(DOLBY_BANDS[i].toFloat()),
                half - (half - inset) * g / span)
        }
        drawPath(smoothCurve(points), color,
            style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
    }
}
