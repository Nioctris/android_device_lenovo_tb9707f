/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.dolby.headphones

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.dolby.DolbyController
import org.lineageos.lenovoparts.ui.Cell
import org.lineageos.lenovoparts.ui.ClickItem
import org.lineageos.lenovoparts.ui.Group
import org.lineageos.lenovoparts.ui.PartsScaffold
import org.lineageos.lenovoparts.ui.accentText
import org.lineageos.lenovoparts.ui.partsText

/** All models of AutoEq with a search; a tap gives the headphones [key] that correction. */
@Composable
fun ModelScreen(key: String, onDone: () -> Unit) {
    val context = LocalContext.current
    val controller = remember { DolbyController.getInstance(context) }
    val store = controller.headphoneStore
    val current = remember { store.curve(key) }
    // Null once they are unplugged and have no correction yet: nothing to give one to.
    val pair = remember {
        controller.currentHeadphones()?.takeIf { it.key == key }
            ?: store.all.keys.firstOrNull { it.key == key }
    }
    if (pair == null) {
        LaunchedEffect(Unit) { onDone() }
        return
    }
    val choose = { curve: HeadphoneCurve? ->
        store.setCurve(pair, curve)
        controller.applyOutput()
        onDone()
    }
    val import = rememberImport { choose(it) }
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    val models by produceState<HeadphoneModels?>(null) {
        value = withContext(Dispatchers.IO) { HeadphoneModels.load(context) }
    }
    LaunchedEffect(models) {
        // Most Bluetooth headphones call themselves by their model.
        val loaded = models ?: return@LaunchedEffect
        if (query == null) {
            query = pair.name.takeIf { it.isNotBlank() && loaded.search(it).isNotEmpty() }
                .orEmpty()
        }
    }
    val text = query.orEmpty()
    val found = remember(models, text) { models?.search(text).orEmpty() }
    val list = rememberLazyListState()
    LaunchedEffect(text) { list.scrollToItem(0) }

    PartsScaffold(stringResource(R.string.hp_pick_title), scroll = false) {
        SearchField(text) { query = it }
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(20.dp)),
            state = list,
            // The insets include the keyboard.
            contentPadding = PaddingValues(
                bottom = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding() +
                    16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (current != null) item {
                Box(Modifier.padding(bottom = 10.dp)) {
                    Group {
                        ClickItem(stringResource(R.string.hp_off), onClick = { choose(null) }) {
                            Icon(Icons.Filled.Close, contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (models != null) item {
                Text(stringResource(R.string.hp_found, found.size),
                    Modifier.padding(start = 4.dp, top = 6.dp, bottom = 6.dp),
                    style = partsText(15, 600), color = accentText())
            }
            itemsIndexed(found) { i, model ->
                ModelItem(model, text, selected = model.model == current?.model &&
                    model.source == current.source, first = i == 0, last = i == found.lastIndex) {
                    choose(model)
                }
            }
            if (models != null) item {
                Box(Modifier.padding(top = 10.dp)) {
                    Group {
                        ClickItem(stringResource(R.string.hp_missing),
                            stringResource(R.string.hp_missing_summary), onClick = import) {
                            Icon(painterResource(R.drawable.ic_file_open),
                                contentDescription = null, modifier = Modifier.size(24.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchField(text: String, onChange: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val label = stringResource(R.string.hp_search)
    Row(
        Modifier.fillMaxWidth().clip(CircleShape).background(colors.surfaceBright)
            .heightIn(min = 56.dp).padding(start = 18.dp, end = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, contentDescription = null, tint = colors.onSurfaceVariant)
        BasicTextField(text, onChange,
            Modifier.weight(1f).semantics { contentDescription = label },
            singleLine = true,
            textStyle = partsText(18).copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false,
                imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        ) { field ->
            Box(Modifier.padding(vertical = 14.dp)) {
                if (text.isEmpty()) {
                    Text(label, style = partsText(18), color = colors.onSurfaceVariant)
                }
                field()
            }
        }
        if (text.isNotEmpty()) {
            IconButton(onClick = { onChange("") }) {
                Icon(Icons.Filled.Close, stringResource(R.string.hp_clear),
                    tint = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ModelItem(
    model: HeadphoneCurve,
    query: String,
    selected: Boolean,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val accent = accentText()
    // A lazy list has no group around its cells to round the outer corners.
    val top = if (first) 20.dp else 4.dp
    val bottom = if (last) 20.dp else 4.dp
    Cell(
        Modifier.clip(RoundedCornerShape(top, top, bottom, bottom)),
        Modifier.background(if (selected) colors.secondaryContainer else colors.surfaceBright)
            .selectable(selected, role = Role.RadioButton, onClick = onClick),
        vertical = 0.dp,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val name = remember(model, query, accent) {
                buildAnnotatedString {
                    append(model.model)
                    for (word in query.split(' ').filter { it.isNotEmpty() }) {
                        val start = model.model.indexOf(word, ignoreCase = true)
                        if (start >= 0) {
                            addStyle(SpanStyle(color = accent), start, start + word.length)
                        }
                    }
                }
            }
            Text(name, Modifier.weight(1f).padding(vertical = 9.dp), style = partsText(17, 500),
                color = colors.onSurface)
            MiniCurve(model.gains, if (selected) accent else colors.onSurfaceVariant,
                Modifier.size(150.dp, 36.dp))
            if (selected) {
                Icon(Icons.Filled.Check, contentDescription = null,
                    modifier = Modifier.size(24.dp), tint = accent)
            }
        }
    }
}
