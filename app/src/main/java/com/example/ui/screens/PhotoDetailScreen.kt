package com.example.ui.screens

import android.media.MediaPlayer
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.PhotoStorageHelper
import com.example.data.WallpaperTarget
import com.example.model.GalleryItem
import com.example.ui.components.LocalMediaImage
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PhotoDetailScreen(
    item: GalleryItem,
    onBack: () -> Unit,
    onEditImage: () -> Unit,
    onShare: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRenameAndMove: (newTitle: String, newAlbum: String) -> Unit,
    onMoveToTrash: () -> Unit,
    onSetWallpaper: (WallpaperTarget) -> Unit = {},
    onRestoreFromTrash: () -> Unit = {},
    onDeletePermanently: () -> Unit = {}
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var showHud by remember { mutableStateOf(true) }
    var showInfoPanel by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showEditDetailsDialog by remember { mutableStateOf(false) }
    var showWallpaperDialog by remember { mutableStateOf(false) }

    var scale by remember(item.itemKey) { mutableFloatStateOf(1f) }
    var offset by remember(item.itemKey) { mutableStateOf(Offset.Zero) }

    val playableVideoUri = remember(item.contentUri, item.localFileName, item.mediaType) {
        if (!item.isVideoItem()) null
        else if (!item.contentUri.isNullOrBlank()) Uri.parse(item.contentUri)
        else PhotoStorageHelper.getLocalVideoFile(context, item.localFileName)?.let { Uri.fromFile(it) }
    }

    val formattedDate = remember(item.createdAtMs) {
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date(item.createdAtMs))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("photo_detail_screen")
    ) {
        if (item.isVideoItem() && playableVideoUri != null) {
            InAppVideoPlayer(
                videoUri = playableVideoUri,
                fallbackDurationMs = item.durationMs,
                showControls = showHud,
                onToggleControls = { showHud = !showHud },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(item.itemKey) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = newScale
                            if (newScale > 1f) {
                                offset = Offset(
                                    x = (offset.x + pan.x).coerceIn(-600f, 600f),
                                    y = (offset.y + pan.y).coerceIn(-600f, 600f)
                                )
                            } else {
                                offset = Offset.Zero
                            }
                        }
                    }
                    .pointerInput(item.itemKey) {
                        detectTapGestures(
                            onTap = { showHud = !showHud },
                            onDoubleTap = {
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.4f
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                LocalMediaImage(
                    item = item,
                    contentDescription = item.title,
                    contentScale = ContentScale.Fit,
                    showVideoOverlay = item.isVideoItem(),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                )
            }
        }

        // Top Bar
        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.82f), Color.Transparent)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Go back",
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (item.isTrashed()) {
                            "In Trash • ${item.albumName}"
                        } else {
                            "${item.albumName} • $formattedDate"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.isTrashed()) MaterialTheme.colorScheme.error else Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { showInfoPanel = !showInfoPanel },
                    modifier = Modifier.testTag("detail_info_toggle_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = "Details",
                        tint = if (showInfoPanel) MaterialTheme.colorScheme.primary else Color.White
                    )
                }
            }
        }

        // Bottom HUD
        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.92f))
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedVisibility(visible = showInfoPanel) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Media Details",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text("Name: ${item.title}", style = MaterialTheme.typography.bodySmall)
                            Text("Folder / Album: ${item.albumName}", style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = if (item.isFromDeviceStorage()) "Source: Phone Storage" else "Source: Mengi G Library",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text("Date: $formattedDate", style = MaterialTheme.typography.bodySmall)
                            if (item.sizeBytes > 0L) {
                                Text("Size: ${PhotoStorageHelper.formatBytes(item.sizeBytes)}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (item.widthPx > 0 && item.heightPx > 0) {
                                Text("Resolution: ${item.widthPx} × ${item.heightPx} px", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.isTrashed()) {
                        DetailDockAction(
                            icon = Icons.Filled.RestoreFromTrash,
                            label = "Restore",
                            tint = MaterialTheme.colorScheme.secondary,
                            testTag = "detail_restore_button",
                            onClick = onRestoreFromTrash
                        )
                        DetailDockAction(
                            icon = Icons.Filled.DeleteForever,
                            label = "Delete Forever",
                            tint = MaterialTheme.colorScheme.error,
                            testTag = "detail_delete_forever_button",
                            onClick = { showDeleteConfirm = true }
                        )
                    } else {
                        if (!item.isVideoItem()) {
                            DetailDockAction(
                                icon = Icons.Filled.Edit,
                                label = "Edit",
                                tint = MaterialTheme.colorScheme.primary,
                                testTag = "detail_edit_button",
                                onClick = onEditImage
                            )
                            DetailDockAction(
                                icon = Icons.Filled.Wallpaper,
                                label = "Wallpaper",
                                tint = Color.White,
                                testTag = "detail_wallpaper_button",
                                onClick = { showWallpaperDialog = true }
                            )
                        }
                        DetailDockAction(
                            icon = Icons.Filled.Share,
                            label = "Share",
                            tint = Color.White,
                            testTag = "detail_share_button",
                            onClick = onShare
                        )
                        DetailDockAction(
                            icon = if (item.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            label = "Favorite",
                            tint = if (item.favorite) MaterialTheme.colorScheme.tertiary else Color.White,
                            testTag = "detail_favorite_button",
                            onClick = onToggleFavorite
                        )
                        if (!item.isFromDeviceStorage()) {
                            DetailDockAction(
                                icon = Icons.AutoMirrored.Filled.DriveFileMove,
                                label = "Album",
                                tint = Color.White,
                                testTag = "detail_album_button",
                                onClick = { showEditDetailsDialog = true }
                            )
                        }
                        DetailDockAction(
                            icon = Icons.Filled.DeleteOutline,
                            label = "Trash",
                            tint = MaterialTheme.colorScheme.error,
                            testTag = "detail_delete_button",
                            onClick = { showDeleteConfirm = true }
                        )
                    }
                }
            }
        }
    }

    if (showEditDetailsDialog) {
        var titleInput by remember(item.itemKey) { mutableStateOf(item.title) }
        var albumInput by remember(item.itemKey) { mutableStateOf(item.albumName) }
        AlertDialog(
            onDismissRequest = { showEditDetailsDialog = false },
            title = { Text("Rename or Move Album") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it.take(80) },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = albumInput,
                        onValueChange = { albumInput = it.take(40) },
                        label = { Text("Album") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameAndMove(titleInput, albumInput)
                        showEditDetailsDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDetailsDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteConfirm) {
        val isAlreadyTrashed = item.isTrashed()
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(if (isAlreadyTrashed) "Delete Permanently?" else "Move to Trash?") },
            text = {
                Text(
                    if (isAlreadyTrashed) {
                        "Permanently delete \"${item.title}\"? This cannot be undone."
                    } else {
                        "\"${item.title}\" will be moved to Trash and kept there with no time limit until you restore or permanently delete it."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        if (isAlreadyTrashed) onDeletePermanently() else onMoveToTrash()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_photo_button")
                ) {
                    Text(if (isAlreadyTrashed) "Delete Forever" else "Move to Trash")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showWallpaperDialog) {
        AlertDialog(
            onDismissRequest = { showWallpaperDialog = false },
            title = { Text("Set as System Wallpaper") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WallpaperTarget.entries.forEach { target ->
                        OutlinedButton(
                            onClick = {
                                showWallpaperDialog = false
                                onSetWallpaper(target)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wallpaper_target_${target.name.lowercase()}")
                        ) {
                            Text(target.label)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showWallpaperDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DetailDockAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 1
        )
    }
}

@Composable
private fun InAppVideoPlayer(
    videoUri: Uri,
    fallbackDurationMs: Long,
    showControls: Boolean,
    onToggleControls: () -> Unit,
    modifier: Modifier = Modifier
) {
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var durationMs by remember { mutableIntStateOf(fallbackDurationMs.toInt().coerceAtLeast(1000)) }
    var currentPosMs by remember { mutableIntStateOf(0) }
    var isSeeking by remember { mutableStateOf(false) }

    LaunchedEffect(videoViewRef, isPlaying, isSeeking) {
        while (true) {
            val vv = videoViewRef
            if (vv != null && !isSeeking) {
                try {
                    if (vv.duration > 0) durationMs = vv.duration
                    currentPosMs = vv.currentPosition.coerceIn(0, durationMs)
                    isPlaying = vv.isPlaying
                } catch (_: Exception) {
                }
            }
            delay(250L)
        }
    }

    DisposableEffect(videoUri) {
        onDispose {
            try {
                videoViewRef?.stopPlayback()
            } catch (_: Exception) {
            }
            mediaPlayerRef = null
            videoViewRef = null
        }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .clickable(onClick = onToggleControls)
            .testTag("in_app_video_player")
    ) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    setVideoURI(videoUri)
                    setOnPreparedListener { mp ->
                        mediaPlayerRef = mp
                        mp.isLooping = true
                        if (mp.duration > 0) durationMs = mp.duration
                        val vol = if (isMuted) 0f else 1f
                        mp.setVolume(vol, vol)
                        start()
                        isPlaying = true
                    }
                    setOnCompletionListener {
                        isPlaying = false
                    }
                    videoViewRef = this
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center)
        )

        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 110.dp, start = 16.dp, end = 16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                val vv = videoViewRef ?: return@IconButton
                                val target = (vv.currentPosition - 5000).coerceAtLeast(0)
                                vv.seekTo(target)
                                currentPosMs = target
                            }
                        ) {
                            Icon(Icons.Filled.Replay5, contentDescription = "Rewind 5 seconds", tint = Color.White)
                        }

                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(52.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    val vv = videoViewRef ?: return@IconButton
                                    if (vv.isPlaying) {
                                        vv.pause()
                                        isPlaying = false
                                    } else {
                                        vv.start()
                                        isPlaying = true
                                    }
                                },
                                modifier = Modifier.testTag("video_play_pause_button")
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause video" else "Play video",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                val vv = videoViewRef ?: return@IconButton
                                val target = (vv.currentPosition + 5000).coerceAtMost(durationMs)
                                vv.seekTo(target)
                                currentPosMs = target
                            }
                        ) {
                            Icon(Icons.Filled.Forward5, contentDescription = "Forward 5 seconds", tint = Color.White)
                        }

                        IconButton(
                            onClick = {
                                isMuted = !isMuted
                                val vol = if (isMuted) 0f else 1f
                                try {
                                    mediaPlayerRef?.setVolume(vol, vol)
                                } catch (_: Exception) {
                                }
                            },
                            modifier = Modifier.testTag("video_mute_button")
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isMuted) "Unmute" else "Mute",
                                tint = Color.White
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = PhotoStorageHelper.formatDurationMs(currentPosMs.toLong()),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                        Slider(
                            value = currentPosMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                            onValueChange = { value ->
                                isSeeking = true
                                currentPosMs = value.toInt()
                            },
                            onValueChangeFinished = {
                                videoViewRef?.seekTo(currentPosMs)
                                isSeeking = false
                            },
                            valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = PhotoStorageHelper.formatDurationMs(durationMs.toLong()),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}
