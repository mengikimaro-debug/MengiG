package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.PhotoStorageHelper
import com.example.model.AlbumSummary
import com.example.model.AppThemeMode
import com.example.model.DeviceStorageStats
import com.example.model.GalleryItem
import com.example.model.GalleryViewMode
import com.example.ui.components.LocalMediaImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumsScreen(
    albums: List<AlbumSummary>,
    favoriteCount: Int,
    favoriteCover: GalleryItem?,
    videoCount: Int,
    videoCover: GalleryItem?,
    trashCount: Int,
    hasLinkedStorage: Boolean,
    storageStats: DeviceStorageStats,
    themeMode: AppThemeMode,
    availableUpdateVersion: String? = null,
    onAlbumClick: (String) -> Unit,
    onFavoritesClick: () -> Unit,
    onVideosClick: () -> Unit,
    onTrashClick: () -> Unit,
    onCreateAlbum: (String) -> Unit,
    onGrantStorageAccess: () -> Unit,
    onRefreshStorage: () -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onOpenUpdates: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var newAlbumName by remember { mutableStateOf("") }
    var showMoreMenu by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("albums_tab_screen")
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            ),
            title = {
                Text(
                    text = stringResource(R.string.tab_albums),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
                )
            },
            actions = {
                IconButton(
                    onClick = {
                        newAlbumName = ""
                        showCreateDialog = true
                    },
                    modifier = Modifier.testTag("create_album_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CreateNewFolder,
                        contentDescription = "New Album"
                    )
                }

                Box {
                    IconButton(
                        onClick = { showMoreMenu = true },
                        modifier = Modifier.testTag("albums_more_menu_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.cd_more_options)
                        )
                    }

                    GalleryOverflowMenu(
                        expanded = showMoreMenu,
                        onDismiss = { showMoreMenu = false },
                        viewMode = GalleryViewMode.GRID,
                        showViewModeOption = false,
                        hasLinkedStorage = hasLinkedStorage,
                        themeMode = themeMode,
                        onSetViewMode = {},
                        onRefreshStorage = onRefreshStorage,
                        onConnectFolder = onGrantStorageAccess,
                        onSetThemeMode = onSetThemeMode,
                        onOpenUpdates = onOpenUpdates
                    )
                }
            }
        )

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 156.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Smart Albums (Favorites & Videos) alongside folder albums
            item(key = "smart_favorites") {
                AlbumGridCard(
                    title = "Favorites",
                    count = favoriteCount,
                    coverItem = favoriteCover,
                    fallbackIcon = Icons.Filled.Favorite,
                    fallbackTint = MaterialTheme.colorScheme.tertiary,
                    testTag = "album_card_favorites",
                    onClick = onFavoritesClick
                )
            }

            item(key = "smart_videos") {
                AlbumGridCard(
                    title = "Videos",
                    count = videoCount,
                    coverItem = videoCover,
                    fallbackIcon = Icons.Filled.Videocam,
                    fallbackTint = MaterialTheme.colorScheme.primary,
                    testTag = "album_card_videos",
                    onClick = onVideosClick
                )
            }

            items(albums, key = { "album_${it.name}" }) { album ->
                AlbumGridCard(
                    title = album.name,
                    count = album.itemCount,
                    coverItem = album.coverItem,
                    fallbackIcon = Icons.Filled.Folder,
                    fallbackTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    testTag = "album_card_${album.name}",
                    onClick = { onAlbumClick(album.name) }
                )
            }

            // Utilities Section (Trash & Phone Storage)
            item(
                key = "utilities_section",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(4.dp))

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onTrashClick)
                            .testTag("albums_trash_row")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.nav_trash),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (trashCount == 0) {
                                        "Empty • Deleted items stay until removed"
                                    } else if (trashCount == 1) {
                                        "1 item • Kept until you delete it"
                                    } else {
                                        "$trashCount items • Kept until you delete them"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onGrantStorageAccess)
                            .testTag("albums_storage_row")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SdStorage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (hasLinkedStorage) "Storage & Permissions (Connected)" else "Storage & System Permissions",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${PhotoStorageHelper.formatBytes(storageStats.freeBytes)} free of ${
                                        PhotoStorageHelper.formatBytes(storageStats.totalBytes)
                                    }",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onOpenUpdates)
                            .testTag("albums_updates_row")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SystemUpdate,
                                contentDescription = null,
                                tint = if (availableUpdateVersion != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "App Updates",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (availableUpdateVersion != null) {
                                        "Update available: $availableUpdateVersion"
                                    } else {
                                        "Version ${BuildConfig.VERSION_NAME} • Auto-check GitHub"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (availableUpdateVersion != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create New Album") },
            text = {
                OutlinedTextField(
                    value = newAlbumName,
                    onValueChange = { newAlbumName = it.take(40) },
                    label = { Text("Album name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_album_name_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newAlbumName.isNotBlank()) {
                            onCreateAlbum(newAlbumName.trim())
                            showCreateDialog = false
                        }
                    },
                    enabled = newAlbumName.isNotBlank(),
                    modifier = Modifier.testTag("confirm_create_album_button")
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AlbumGridCard(
    title: String,
    count: Int,
    coverItem: GalleryItem?,
    fallbackIcon: ImageVector,
    fallbackTint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            if (coverItem != null) {
                LocalMediaImage(
                    item = coverItem,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = null,
                    tint = fallbackTint.copy(alpha = 0.65f),
                    modifier = Modifier.size(42.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
        Text(
            text = if (count == 1) "1 item" else "$count items",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumDetailScreen(
    albumName: String,
    items: List<GalleryItem>,
    showAddButton: Boolean = true,
    onBack: () -> Unit,
    onItemClick: (GalleryItem) -> Unit,
    onAddToAlbumClick: () -> Unit
) {
    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(albumName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (items.size == 1) "1 item" else "${items.size} items",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    if (showAddButton) {
                        IconButton(
                            onClick = onAddToAlbumClick,
                            modifier = Modifier.testTag("album_add_media_button")
                        ) {
                            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = "Add to album")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(48.dp)
                    )
                    Text("No items in $albumName", style = MaterialTheme.typography.titleMedium)
                    if (showAddButton) {
                        Button(onClick = onAddToAlbumClick) {
                            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Add Photos or Videos")
                        }
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 112.dp),
                horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                verticalArrangement = Arrangement.spacedBy(2.5.dp),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + 4.dp,
                    bottom = innerPadding.calculateBottomPadding() + 24.dp
                ),
                modifier = Modifier.fillMaxSize()
            ) {
                items(items, key = { it.itemKey }) { item ->
                    MediaGridTile(
                        item = item,
                        isSelected = false,
                        onClick = { onItemClick(item) },
                        onLongClick = {}
                    )
                }
            }
        }
    }
}
