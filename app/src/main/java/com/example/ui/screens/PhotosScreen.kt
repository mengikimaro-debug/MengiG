package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PhotoStorageHelper
import com.example.model.AppThemeMode
import com.example.model.GalleryItem
import com.example.model.GalleryViewMode
import com.example.model.MediaFilterType
import com.example.ui.components.LocalMediaImage
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class DateGroup(
    val label: String,
    val items: List<GalleryItem>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotosScreen(
    items: List<GalleryItem>,
    hasLinkedStorage: Boolean,
    searchQuery: String,
    mediaFilter: MediaFilterType,
    viewMode: GalleryViewMode,
    themeMode: AppThemeMode,
    busy: Boolean,
    selectedKeys: Set<String>,
    onRefreshStorage: () -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onGrantStorageAccess: () -> Unit,
    onOpenUpdates: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectMediaFilter: (MediaFilterType) -> Unit,
    onSetViewMode: (GalleryViewMode) -> Unit,
    onItemClick: (GalleryItem) -> Unit,
    onItemLongClick: (GalleryItem) -> Unit,
    onClearSelection: () -> Unit,
    onShareSelected: () -> Unit,
    onMoveSelectedToAlbum: () -> Unit,
    onDeleteSelected: () -> Unit,
    onAddMediaClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSearchBar by remember { mutableStateOf(searchQuery.isNotBlank()) }
    var showMoreMenu by remember { mutableStateOf(false) }

    val dateGroups = remember(items) { groupItemsByDate(items) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("photos_tab_screen")
    ) {
        // Clean Top App Bar (switches seamlessly to contextual bar on multi-select)
        AnimatedContent(
            targetState = selectedKeys.isNotEmpty(),
            transitionSpec = { fadeIn(tween(150)).togetherWith(fadeOut(tween(120))) },
            label = "photosTopBar"
        ) { inSelectionMode ->
            if (inSelectionMode) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    navigationIcon = {
                        IconButton(onClick = onClearSelection) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear selection")
                        }
                    },
                    title = {
                        Text(
                            text = "${selectedKeys.size} selected",
                            style = MaterialTheme.typography.titleMedium
                        )
                    },
                    actions = {
                        IconButton(onClick = onShareSelected, modifier = Modifier.testTag("batch_share_btn")) {
                            Icon(Icons.Filled.Share, contentDescription = "Share")
                        }
                        IconButton(onClick = onMoveSelectedToAlbum, modifier = Modifier.testTag("batch_move_album_btn")) {
                            Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "Move to album")
                        }
                        IconButton(onClick = onDeleteSelected, modifier = Modifier.testTag("batch_delete_btn")) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Move to Trash",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                )
            } else {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                if (showSearchBar && searchQuery.isNotBlank()) {
                                    onSearchQueryChange("")
                                }
                                showSearchBar = !showSearchBar
                            },
                            modifier = Modifier.testTag("photos_search_toggle_btn")
                        ) {
                            Icon(
                                imageVector = if (showSearchBar) Icons.Filled.Close else Icons.Filled.Search,
                                contentDescription = stringResource(R.string.cd_search)
                            )
                        }

                        IconButton(
                            onClick = onAddMediaClick,
                            modifier = Modifier.testTag("photos_add_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = stringResource(R.string.cd_add_media)
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { showMoreMenu = true },
                                modifier = Modifier.testTag("photos_more_menu_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = stringResource(R.string.cd_more_options)
                                )
                            }

                            GalleryOverflowMenu(
                                expanded = showMoreMenu,
                                onDismiss = { showMoreMenu = false },
                                viewMode = viewMode,
                                showViewModeOption = true,
                                hasLinkedStorage = hasLinkedStorage,
                                themeMode = themeMode,
                                onSetViewMode = onSetViewMode,
                                onRefreshStorage = onRefreshStorage,
                                onConnectFolder = onGrantStorageAccess,
                                onSetThemeMode = onSetThemeMode,
                                onOpenUpdates = onOpenUpdates
                            )
                        }
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = showSearchBar && selectedKeys.isEmpty(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.search_hint),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_clear_search))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gallery_search_input")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MediaFilterType.entries.forEach { type ->
                        FilterChip(
                            selected = mediaFilter == type,
                            onClick = { onSelectMediaFilter(type) },
                            label = { Text(type.label) },
                            modifier = Modifier.testTag("filter_chip_${type.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (busy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (items.isEmpty()) {
            val hasFilter = searchQuery.isNotBlank() || mediaFilter != MediaFilterType.ALL
            GalleryEmptyState(
                hasFilter = hasFilter,
                hasLinkedStorage = hasLinkedStorage,
                onClearFilter = {
                    onSearchQueryChange("")
                    onSelectMediaFilter(MediaFilterType.ALL)
                },
                onGrantStorageAccess = onGrantStorageAccess,
                onAddMediaClick = onAddMediaClick
            )
        } else if (viewMode == GalleryViewMode.GRID) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 112.dp),
                horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                verticalArrangement = Arrangement.spacedBy(2.5.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("gallery_grid")
            ) {
                dateGroups.forEach { group ->
                    item(
                        key = "header_${group.label}",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        Text(
                            text = group.label,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 6.dp)
                        )
                    }
                    items(group.items, key = { it.itemKey }) { item ->
                        MediaGridTile(
                            item = item,
                            isSelected = item.itemKey in selectedKeys,
                            onClick = { onItemClick(item) },
                            onLongClick = { onItemLongClick(item) }
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(vertical = 8.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("gallery_list")
            ) {
                dateGroups.forEach { group ->
                    item(key = "list_header_${group.label}") {
                        Text(
                            text = group.label,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    items(group.items, key = { it.itemKey }) { item ->
                        MediaListRow(
                            item = item,
                            isSelected = item.itemKey in selectedKeys,
                            onClick = { onItemClick(item) },
                            onLongClick = { onItemLongClick(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GalleryOverflowMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    viewMode: GalleryViewMode,
    showViewModeOption: Boolean,
    hasLinkedStorage: Boolean,
    themeMode: AppThemeMode,
    onSetViewMode: (GalleryViewMode) -> Unit,
    onRefreshStorage: () -> Unit,
    onConnectFolder: () -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onOpenUpdates: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss
    ) {
        if (showViewModeOption) {
            DropdownMenuItem(
                text = {
                    Text(if (viewMode == GalleryViewMode.GRID) "List view" else "Grid view")
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (viewMode == GalleryViewMode.GRID) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
                        contentDescription = null
                    )
                },
                onClick = {
                    onDismiss()
                    onSetViewMode(
                        if (viewMode == GalleryViewMode.GRID) GalleryViewMode.LIST else GalleryViewMode.GRID
                    )
                }
            )
        }

        DropdownMenuItem(
            text = { Text(stringResource(R.string.connect_storage)) },
            leadingIcon = { Icon(Icons.Filled.FolderOpen, contentDescription = null) },
            onClick = {
                onDismiss()
                onConnectFolder()
            }
        )

        DropdownMenuItem(
            text = { Text("Refresh & auto-scan") },
            leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
            onClick = {
                onDismiss()
                onRefreshStorage()
            }
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        AppThemeMode.entries.forEach { mode ->
            val icon = when (mode) {
                AppThemeMode.SYSTEM -> Icons.Filled.BrightnessAuto
                AppThemeMode.LIGHT -> Icons.Filled.LightMode
                AppThemeMode.DARK -> Icons.Filled.DarkMode
            }
            DropdownMenuItem(
                text = { Text("Theme: ${mode.label}") },
                leadingIcon = { Icon(icon, contentDescription = null) },
                trailingIcon = {
                    if (themeMode == mode) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                onClick = {
                    onDismiss()
                    onSetThemeMode(mode)
                }
            )
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        DropdownMenuItem(
            text = { Text("App updates") },
            leadingIcon = { Icon(Icons.Filled.SystemUpdate, contentDescription = null) },
            onClick = {
                onDismiss()
                onOpenUpdates()
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaGridTile(
    item: GalleryItem,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val tileScale by animateFloatAsState(
        targetValue = if (isSelected) 0.88f else 1f,
        animationSpec = tween(140),
        label = "gridTileScale"
    )

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = tileScale
                scaleY = tileScale
            }
            .clip(RoundedCornerShape(if (isSelected) 8.dp else 2.dp))
            .then(
                if (isSelected) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                } else {
                    Modifier
                }
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("photo_grid_item_${item.itemKey}")
    ) {
        LocalMediaImage(
            item = item,
            contentDescription = item.title,
            showVideoOverlay = true,
            modifier = Modifier.fillMaxSize()
        )

        if (isSelected) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .background(Color.White, CircleShape)
            )
        } else if (item.favorite) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = "Favorite",
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(16.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaListRow(
    item: GalleryItem,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val rowBg = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    } else {
        Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("photo_list_item_${item.itemKey}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(8.dp))
        ) {
            LocalMediaImage(
                item = item,
                contentDescription = item.title,
                showVideoOverlay = true,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.albumName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (item.isVideoItem()) {
                    Icon(
                        imageVector = Icons.Filled.Videocam,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                }
                if (item.sizeBytes > 0L) {
                    Text(
                        text = "• ${PhotoStorageHelper.formatBytes(item.sizeBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (isSelected) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        } else if (item.favorite) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = "Favorite",
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun GalleryEmptyState(
    hasFilter: Boolean,
    hasLinkedStorage: Boolean,
    onClearFilter: () -> Unit,
    onGrantStorageAccess: () -> Unit,
    onAddMediaClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (hasFilter) Icons.Filled.Search else Icons.Filled.PhotoLibrary,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(56.dp)
            )
            Text(
                text = when {
                    hasFilter -> "No matching photos or videos"
                    else -> "No photos yet"
                },
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = when {
                    hasFilter -> "Try a different keyword or clear the filter."
                    !hasLinkedStorage -> "Connect a phone folder (such as DCIM or Pictures) to load photos automatically, or pick photos from your device."
                    else -> "Tap Add to import photos and videos or take a photo."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            if (hasFilter) {
                TextButton(onClick = onClearFilter) {
                    Text("Show All")
                }
            } else {
                if (!hasLinkedStorage) {
                    Button(
                        onClick = onGrantStorageAccess,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("empty_state_allow_storage_btn")
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.connect_storage))
                    }
                }
                OutlinedButton(
                    onClick = onAddMediaClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("empty_state_add_media_button")
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.pick_from_device))
                }
            }
        }
    }
}

private fun groupItemsByDate(items: List<GalleryItem>): List<DateGroup> {
    if (items.isEmpty()) return emptyList()
    val nowCal = Calendar.getInstance()
    val todayYear = nowCal.get(Calendar.YEAR)
    val todayDay = nowCal.get(Calendar.DAY_OF_YEAR)

    val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val yesterdayYear = yesterdayCal.get(Calendar.YEAR)
    val yesterdayDay = yesterdayCal.get(Calendar.DAY_OF_YEAR)

    val sameYearFormat = SimpleDateFormat("EEE, MMM d", Locale.US)
    val fullDateFormat = SimpleDateFormat("MMM d, yyyy", Locale.US)
    val itemCal = Calendar.getInstance()

    val grouped = linkedMapOf<String, MutableList<GalleryItem>>()
    items.forEach { item ->
        itemCal.timeInMillis = item.createdAtMs
        val y = itemCal.get(Calendar.YEAR)
        val d = itemCal.get(Calendar.DAY_OF_YEAR)
        val label = when {
            y == todayYear && d == todayDay -> "Today"
            y == yesterdayYear && d == yesterdayDay -> "Yesterday"
            y == todayYear -> sameYearFormat.format(Date(item.createdAtMs))
            else -> fullDateFormat.format(Date(item.createdAtMs))
        }
        grouped.getOrPut(label) { mutableListOf() }.add(item)
    }

    return grouped.map { (label, list) -> DateGroup(label = label, items = list) }
}
