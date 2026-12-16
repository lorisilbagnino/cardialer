package com.cardialer.app.ui.favorites

import com.cardialer.app.ui.common.displayNumber
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardialer.app.R
import com.cardialer.app.ui.common.ContactAvatar
import com.cardialer.app.ui.common.numberTypeLabel
import com.cardialer.app.ui.common.placeCall
import com.cardialer.app.ui.contacts.NumbersSheet
import com.cardialer.core.data.Favorite
import com.cardialer.core.model.Contact
import com.cardialer.core.model.DataSource
import com.cardialer.core.model.FavoritesLayout
import com.cardialer.core.model.PhoneNumber
import com.cardialer.core.model.PhoneNumbers
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun FavoritesScreen(modifier: Modifier = Modifier, viewModel: FavoritesViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val layout by viewModel.layout.collectAsStateWithLifecycle()
    val importable by viewModel.importable.collectAsStateWithLifecycle()
    val frequent by viewModel.frequent.collectAsStateWithLifecycle()
    var frequentSheet by remember { mutableStateOf<Contact?>(null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var sheetKey by remember { mutableStateOf<String?>(null) }
    val list = favorites ?: return

    // Ordine locale durante il trascinamento; si salva quando si rilascia.
    var items by remember(list) { mutableStateOf(list) }
    val commit = { viewModel.reorder(items.map { it.key }) }
    LaunchedEffect(list.isEmpty()) { if (list.isEmpty()) editing = false }

    val frequentTabSaved by viewModel.frequentTab.collectAsStateWithLifecycle()
    // Le tab compaiono solo se ci sono frequenti; mentre si riordinano i preferiti restano nascoste.
    val showTabs = frequent.isNotEmpty() && !editing
    val onFrequent = showTabs && frequentTabSaved
    val onCallFrequent = { item: FrequentItem -> placeCall(context, item.number) }
    val onLongPressFrequent = { item: FrequentItem -> item.contact?.let { frequentSheet = it }; Unit }

    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showTabs) {
                Box(Modifier.weight(1f)) {
                    FavoritesTabs(onFrequent, viewModel::showFrequentTab)
                }
            } else {
                Text(stringResource(R.string.nav_favorites), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            }
            if (list.isNotEmpty() || onFrequent) {
                IconButton(onClick = viewModel::toggleLayout, modifier = Modifier.size(64.dp)) {
                    Icon(
                        if (layout == FavoritesLayout.GRID) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
                        contentDescription = stringResource(if (layout == FavoritesLayout.GRID) R.string.layout_list else R.string.layout_grid),
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
            if (list.isNotEmpty() && !onFrequent) {
                IconButton(onClick = { editing = !editing }, modifier = Modifier.size(64.dp)) {
                    Icon(
                        if (editing) Icons.Filled.Check else Icons.Filled.Edit,
                        contentDescription = stringResource(if (editing) R.string.favorites_done else R.string.favorites_edit),
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
        }
        if (editing && importable.isNotEmpty()) {
            Button(onClick = viewModel::importStarred, modifier = Modifier.heightIn(min = 56.dp)) {
                Text(stringResource(R.string.favorites_import, importable.size))
            }
        }
        if (editing) {
            Text(stringResource(R.string.favorites_edit_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                onFrequent && layout == FavoritesLayout.GRID -> FrequentGrid(frequent, onCallFrequent, onLongPressFrequent)
                onFrequent -> FrequentList(frequent, onCallFrequent, onLongPressFrequent)
                list.isEmpty() -> EmptyFavorites(importable.size, viewModel::importStarred)
                layout == FavoritesLayout.GRID -> FavoritesGrid(items, editing, { items = it }, commit, viewModel::remove, onCall = { placeCall(context, it.numberToCall) }, onLongPress = { sheetKey = it.key })
                else -> FavoritesList(items, editing, { items = it }, commit, viewModel::remove, onCall = { placeCall(context, it.numberToCall) }, onLongPress = { sheetKey = it.key })
            }
        }
    }

    frequentSheet?.let { contact ->
        NumbersSheet(
            contact = contact,
            onDismiss = { frequentSheet = null },
            onCall = { number ->
                frequentSheet = null
                placeCall(context, number)
            },
            onSetDefault = { number -> viewModel.setPreferredNumber(contact, number) },
            isFavorite = false,
            onToggleFavorite = {
                frequentSheet = null
                viewModel.addFavorite(contact)
            },
        )
    }

    val shown = list.firstOrNull { it.key == sheetKey }
    if (shown != null) {
        NumbersSheet(
            contact = shown.contact ?: shown.asContact(),
            onDismiss = { sheetKey = null },
            onCall = { number ->
                sheetKey = null
                placeCall(context, number)
            },
            onSetDefault = { number -> shown.contact?.let { viewModel.setPreferredNumber(it, number) } },
            isFavorite = true,
            onToggleFavorite = {
                sheetKey = null
                viewModel.remove(shown.key)
            },
        )
    }
}

/** Selettore Preferiti | Frequenti, con pulsanti alti per il tocco in auto. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FavoritesTabs(onFrequent: Boolean, onSelect: (Boolean) -> Unit) {
    val labels = listOf(R.string.nav_favorites, R.string.favorites_frequent)
    SingleChoiceSegmentedButtonRow(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
        labels.forEachIndexed { index, label ->
            val frequentButton = index == 1
            SegmentedButton(
                selected = onFrequent == frequentButton,
                onClick = { onSelect(frequentButton) },
                shape = SegmentedButtonDefaults.itemShape(index, labels.size),
                modifier = Modifier.heightIn(min = 56.dp),
            ) {
                Text(stringResource(label), style = MaterialTheme.typography.titleMedium, maxLines = 1)
            }
        }
    }
}

private fun FrequentItem.asContact() = contact ?: Contact(number, name, listOf(PhoneNumber(number)), DataSource.DEVICE)

/** Numeri chiamati spesso, a riquadri come i preferiti (senza riordino: l'ordine è per frequenza). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FrequentGrid(items: List<FrequentItem>, onCall: (FrequentItem) -> Unit, onLongPress: (FrequentItem) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(168.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(items, key = { it.number }) { item ->
            Column(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .combinedClickable(role = Role.Button, onClick = { onCall(item) }, onLongClick = { onLongPress(item) })
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ContactAvatar(item.asContact(), size = 96.dp)
                Text(
                    item.name,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FrequentList(items: List<FrequentItem>, onCall: (FrequentItem) -> Unit, onLongPress: (FrequentItem) -> Unit) {
    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items, key = { it.number }) { item ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 88.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .combinedClickable(role = Role.Button, onClick = { onCall(item) }, onLongClick = { onLongPress(item) })
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ContactAvatar(item.asContact())
                Column(Modifier.weight(1f)) {
                    Text(item.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val number = item.contact?.numbers?.firstOrNull { PhoneNumbers.sameNumber(it.number, item.number) }
                    Text(
                        if (number != null) "${numberTypeLabel(number)} · ${displayNumber(item.number)}" else displayNumber(item.number),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun Favorite.asContact() = Contact(key, name, listOf(PhoneNumber(fallbackNumber)), DataSource.DEVICE)

@Composable
private fun EmptyFavorites(importableCount: Int, onImport: () -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(72.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.favorites_empty_hint), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (importableCount > 0) {
            Button(onClick = onImport, modifier = Modifier.heightIn(min = 64.dp), contentPadding = PaddingValues(horizontal = 32.dp)) {
                Text(stringResource(R.string.favorites_import, importableCount), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

private fun <T> List<T>.move(from: Int, to: Int): List<T> = toMutableList().apply { add(to, removeAt(from)) }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoritesGrid(
    items: List<Favorite>,
    editing: Boolean,
    onMove: (List<Favorite>) -> Unit,
    onCommit: () -> Unit,
    onRemove: (String) -> Unit,
    onCall: (Favorite) -> Unit,
    onLongPress: (Favorite) -> Unit,
) {
    val gridState = rememberLazyGridState()
    val reorderState = rememberReorderableLazyGridState(gridState) { from, to -> onMove(items.move(from.index, to.index)) }
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(168.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(items, key = { it.key }) { fav ->
            ReorderableItem(reorderState, key = fav.key) { dragging ->
                val tileModifier = if (editing) {
                    Modifier.longPressDraggableHandle(onDragStopped = { onCommit() })
                } else {
                    Modifier.combinedClickable(role = Role.Button, onClick = { onCall(fav) }, onLongClick = { onLongPress(fav) })
                }
                Box(
                    Modifier
                        .scale(if (dragging) 1.06f else 1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (dragging) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                        .then(tileModifier),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ContactAvatar(fav.contact ?: fav.asContact(), size = 96.dp)
                        Text(
                            fav.name,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            minLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (editing) {
                        RemoveBadge(Modifier.align(Alignment.TopEnd)) { onRemove(fav.key) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoritesList(
    items: List<Favorite>,
    editing: Boolean,
    onMove: (List<Favorite>) -> Unit,
    onCommit: () -> Unit,
    onRemove: (String) -> Unit,
    onCall: (Favorite) -> Unit,
    onLongPress: (Favorite) -> Unit,
) {
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to -> onMove(items.move(from.index, to.index)) }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items, key = { it.key }) { fav ->
            ReorderableItem(reorderState, key = fav.key) { dragging ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 88.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (dragging) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                        .then(
                            if (editing) Modifier
                            else Modifier.combinedClickable(role = Role.Button, onClick = { onCall(fav) }, onLongClick = { onLongPress(fav) }),
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (editing) {
                        Icon(
                            Icons.Filled.DragHandle,
                            contentDescription = stringResource(R.string.favorites_drag),
                            modifier = Modifier.size(56.dp).padding(12.dp).draggableHandle(onDragStopped = { onCommit() }),
                        )
                    }
                    ContactAvatar(fav.contact ?: fav.asContact())
                    Column(Modifier.weight(1f)) {
                        Text(fav.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val number = fav.contact?.defaultNumber
                        Text(
                            if (number != null) "${numberTypeLabel(number)} · ${displayNumber(number.number)}" else displayNumber(fav.fallbackNumber),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    if (editing) RemoveBadge { onRemove(fav.key) }
                }
            }
        }
    }
}

@Composable
private fun RemoveBadge(modifier: Modifier = Modifier, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = modifier.size(56.dp)) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Filled.Close,
                contentDescription = stringResource(R.string.favorite_remove),
                tint = MaterialTheme.colorScheme.onError,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
