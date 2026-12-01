package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AppUpdateManager
import com.example.data.AppUpdateState
import com.example.data.GalleryDatabase
import com.example.data.GalleryRepository
import com.example.data.PhotoStorageHelper
import com.example.data.ThemePreferences
import com.example.model.GalleryItem
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.PhoneStorageSheet
import com.example.ui.screens.AlbumDetailScreen
import com.example.ui.screens.AlbumsScreen
import com.example.ui.screens.PhotoDetailScreen
import com.example.ui.screens.PhotoEditorScreen
import com.example.ui.screens.PhotosScreen
import com.example.ui.screens.TrashScreen
import com.example.ui.theme.PichaWinguTheme
import com.example.viewmodel.GalleryViewModel
import kotlinx.coroutines.launch

private enum class GalleryTab {
    PHOTOS,
    ALBUMS
}

private sealed interface GalleryOverlay {
    data object None : GalleryOverlay
    data class Detail(val itemKey: String) : GalleryOverlay
    data class ExternalDetail(val item: GalleryItem) : GalleryOverlay
    data class Editor(val itemKey: String) : GalleryOverlay
    data class Album(val albumName: String) : GalleryOverlay
    data object Favorites : GalleryOverlay
    data object Videos : GalleryOverlay
    data object Trash : GalleryOverlay
}

class MainActivity : ComponentActivity() {
    private val latestIntentState = mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        latestIntentState.value = intent
        enableEdgeToEdge()
        setContent {
            MengiGalleryApp(
                incomingIntent = latestIntentState.value,
                onIntentConsumed = { latestIntentState.value = null },
                onPickResult = { uri ->
                    val resultIntent = Intent().apply {
                        data = uri
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    setResult(Activity.RESULT_OK, resultIntent)
                    finish()
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        latestIntentState.value = intent
    }
}

@Composable
private fun MengiGalleryApp(
    incomingIntent: Intent?,
    onIntentConsumed: () -> Unit,
    onPickResult: (Uri) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: GalleryViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val db = GalleryDatabase.getInstance(context.applicationContext)
                GalleryViewModel(
                    repository = GalleryRepository(context.applicationContext, db.mediaDao()),
                    themePreferences = ThemePreferences(context.applicationContext),
                    appUpdateManager = AppUpdateManager(context.applicationContext)
                )
            }
        }
    )

    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val updateSettings by viewModel.updateSettings.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val allMedia by viewModel.allMedia.collectAsStateWithLifecycle()
    val trashedMedia by viewModel.trashedMedia.collectAsStateWithLifecycle()
    val filteredMedia by viewModel.filteredMedia.collectAsStateWithLifecycle()
    val videoMedia by viewModel.videoMedia.collectAsStateWithLifecycle()
    val favoriteMedia by viewModel.favoriteMedia.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val linkedFolders by viewModel.linkedFolders.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val mediaFilter by viewModel.mediaFilter.collectAsStateWithLifecycle()
    val viewMode by viewModel.viewMode.collectAsStateWithLifecycle()
    val selectedKeys by viewModel.selectedKeys.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(GalleryTab.PHOTOS) }
    var activeOverlay by remember { mutableStateOf<GalleryOverlay>(GalleryOverlay.None) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showMoveAlbumDialog by remember { mutableStateOf(false) }
    var showStorageSheet by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var importTargetAlbum by remember { mutableStateOf("Camera") }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraCapture by remember { mutableStateOf(false) }
    var isSystemPickMode by remember { mutableStateOf(false) }

    var cameraGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var notificationsGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val availableUpdateVersion = (updateState as? AppUpdateState.UpdateAvailable)?.latestVersion

    LaunchedEffect(updateState, updateSettings.dismissedVersion) {
        val available = updateState as? AppUpdateState.UpdateAvailable
        if (available != null && available.latestVersion != updateSettings.dismissedVersion) {
            AppUpdateManager.postUpdateNotification(context, available.latestVersion)
            showUpdateDialog = true
        }
    }

    // Process Android System intents (VIEW, SEND, SEND_MULTIPLE, GET_CONTENT, PICK)
    LaunchedEffect(incomingIntent) {
        val intent = incomingIntent ?: return@LaunchedEffect
        val action = intent.action
        when (action) {
            Intent.ACTION_GET_CONTENT, Intent.ACTION_PICK -> {
                isSystemPickMode = true
                viewModel.showMessage("Tap a photo or video to select it.")
            }

            Intent.ACTION_VIEW -> {
                val viewUri = intent.data
                if (viewUri != null) {
                    val externalItem = PhotoStorageHelper.buildExternalGalleryItem(
                        context = context,
                        uri = viewUri,
                        mimeOverride = intent.type
                    )
                    activeOverlay = GalleryOverlay.ExternalDetail(externalItem)
                }
            }

            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val sharedUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (sharedUri != null) {
                    viewModel.importMedia(listOf(sharedUri), targetAlbum = "Shared")
                }
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                val sharedUris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (!sharedUris.isNullOrEmpty()) {
                    viewModel.importMedia(sharedUris, targetAlbum = "Shared")
                }
            }
        }
        onIntentConsumed()
    }

    // Automatically re-scan MediaStore, SAF storage folders, and OS permission state on resume
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                cameraGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                notificationsGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                viewModel.refreshDeviceStorage(showToast = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Live MediaStore + linked SAF folder ContentObservers so new photos & videos appear automatically
    DisposableEffect(context, linkedFolders) {
        val handler = Handler(Looper.getMainLooper())
        val refreshRunnable = Runnable {
            viewModel.refreshDeviceStorage(showToast = false)
        }
        val mediaObserver = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                handler.removeCallbacks(refreshRunnable)
                handler.postDelayed(refreshRunnable, 400L)
            }
        }
        try {
            context.contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                mediaObserver
            )
            context.contentResolver.registerContentObserver(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                true,
                mediaObserver
            )
            linkedFolders.forEach { folder ->
                try {
                    val treeUri = Uri.parse(folder.treeUri)
                    val docId = DocumentsContract.getTreeDocumentId(treeUri)
                    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
                    context.contentResolver.registerContentObserver(childrenUri, true, mediaObserver)
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
        onDispose {
            handler.removeCallbacks(refreshRunnable)
            try {
                context.contentResolver.unregisterContentObserver(mediaObserver)
            } catch (_: Exception) {
            }
        }
    }

    // Play-Policy compliant Android Storage Folder Permission (SAF OpenDocumentTree)
    val folderTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.onStorageFolderGranted(treeUri)
        }
    }

    // Zero-permission Android Photo & Video Picker
    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importMedia(uris, targetAlbum = importTargetAlbum)
        }
    }

    // Camera capture with runtime CAMERA permission
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            viewModel.importMedia(listOf(uri), targetAlbum = importTargetAlbum)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        cameraGranted = granted
        val shouldLaunch = pendingCameraCapture
        pendingCameraCapture = false
        if (granted && shouldLaunch) {
            val outUri = PhotoStorageHelper.createCameraOutputUri(context)
            pendingCameraUri = outUri
            cameraLauncher.launch(outUri)
        } else if (granted) {
            viewModel.showMessage("Camera permission granted.")
        } else {
            viewModel.showMessage("Camera permission denied. Enable it in Storage & System Permissions.")
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsGranted = granted
        viewModel.showMessage(
            if (granted) "Notifications enabled." else "Notifications permission denied."
        )
    }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val launchStoragePermission: () -> Unit = {
        showStorageSheet = true
    }

    val launchFolderPickerForSubPath: (String) -> Unit = { subPath ->
        folderTreeLauncher.launch(PhotoStorageHelper.getInitialUriForFolder(subPath))
    }

    val launchPickMedia: () -> Unit = {
        mediaPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
        )
    }

    val launchCamera: () -> Unit = {
        val hasCamera = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCamera) {
            val outUri = PhotoStorageHelper.createCameraOutputUri(context)
            pendingCameraUri = outUri
            cameraLauncher.launch(outUri)
        } else {
            pendingCameraCapture = true
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val handleItemOpen: (GalleryItem) -> Unit = { item ->
        if (isSystemPickMode) {
            val pickUri = if (!item.contentUri.isNullOrBlank()) {
                Uri.parse(item.contentUri)
            } else {
                val file = if (item.isVideoItem()) {
                    PhotoStorageHelper.getLocalVideoFile(context, item.localFileName)
                } else {
                    PhotoStorageHelper.getLocalPhotoFile(context, item.localFileName)
                }
                file?.let { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) }
            }
            if (pickUri != null) {
                onPickResult(pickUri)
            }
        } else {
            activeOverlay = GalleryOverlay.Detail(item.itemKey)
        }
    }

    PichaWinguTheme(themeMode = themeMode) {
        Box(modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 840.dp

                val mainContent: @Composable (Modifier) -> Unit = { contentModifier ->
                    AnimatedContent(
                        targetState = currentTab,
                        transitionSpec = { fadeIn(tween(160)).togetherWith(fadeOut(tween(120))) },
                        label = "tabContent",
                        modifier = contentModifier
                    ) { tab ->
                        when (tab) {
                            GalleryTab.PHOTOS -> {
                                PhotosScreen(
                                    items = filteredMedia,
                                    hasLinkedStorage = linkedFolders.isNotEmpty(),
                                    searchQuery = searchQuery,
                                    mediaFilter = mediaFilter,
                                    viewMode = viewMode,
                                    themeMode = themeMode,
                                    busy = busy,
                                    selectedKeys = selectedKeys,
                                    onRefreshStorage = { viewModel.refreshDeviceStorage(showToast = true) },
                                    onSetThemeMode = viewModel::setThemeMode,
                                    onGrantStorageAccess = launchStoragePermission,
                                    onOpenUpdates = { showUpdateDialog = true },
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onSelectMediaFilter = viewModel::setMediaFilter,
                                    onSetViewMode = viewModel::setViewMode,
                                    onItemClick = { item ->
                                        if (selectedKeys.isNotEmpty()) {
                                            viewModel.toggleSelection(item.itemKey)
                                        } else {
                                            handleItemOpen(item)
                                        }
                                    },
                                    onItemLongClick = { item ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.toggleSelection(item.itemKey)
                                    },
                                    onClearSelection = viewModel::clearSelection,
                                    onShareSelected = {
                                        val picked = allMedia.filter { it.itemKey in selectedKeys }
                                        if (picked.isNotEmpty()) {
                                            PhotoStorageHelper.shareMediaItems(context, picked)
                                            viewModel.clearSelection()
                                        }
                                    },
                                    onMoveSelectedToAlbum = { showMoveAlbumDialog = true },
                                    onDeleteSelected = {
                                        val picked = allMedia.filter { it.itemKey in selectedKeys }
                                        viewModel.moveToTrash(picked)
                                    },
                                    onAddMediaClick = {
                                        importTargetAlbum = "Camera"
                                        showAddDialog = true
                                    }
                                )
                            }

                            GalleryTab.ALBUMS -> {
                                AlbumsScreen(
                                    albums = albums,
                                    favoriteCount = favoriteMedia.size,
                                    favoriteCover = favoriteMedia.firstOrNull(),
                                    videoCount = videoMedia.size,
                                    videoCover = videoMedia.firstOrNull(),
                                    trashCount = trashedMedia.size,
                                    hasLinkedStorage = linkedFolders.isNotEmpty(),
                                    storageStats = storageStats,
                                    themeMode = themeMode,
                                    availableUpdateVersion = availableUpdateVersion,
                                    onAlbumClick = { albumName ->
                                        activeOverlay = GalleryOverlay.Album(albumName)
                                    },
                                    onFavoritesClick = { activeOverlay = GalleryOverlay.Favorites },
                                    onVideosClick = { activeOverlay = GalleryOverlay.Videos },
                                    onTrashClick = {
                                        viewModel.clearSelection()
                                        activeOverlay = GalleryOverlay.Trash
                                    },
                                    onCreateAlbum = viewModel::createAlbum,
                                    onGrantStorageAccess = launchStoragePermission,
                                    onRefreshStorage = { viewModel.refreshDeviceStorage(showToast = true) },
                                    onSetThemeMode = viewModel::setThemeMode,
                                    onOpenUpdates = { showUpdateDialog = true }
                                )
                            }
                        }
                    }
                }

                if (useNavigationRail) {
                    Scaffold(
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                Spacer(modifier = Modifier.height(16.dp))
                                NavigationRailItem(
                                    selected = currentTab == GalleryTab.PHOTOS,
                                    onClick = {
                                        currentTab = GalleryTab.PHOTOS
                                        viewModel.clearSelection()
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (currentTab == GalleryTab.PHOTOS) Icons.Filled.PhotoLibrary else Icons.Outlined.PhotoLibrary,
                                            contentDescription = null
                                        )
                                    },
                                    label = { Text(stringResource(R.string.tab_photos)) },
                                    modifier = Modifier.testTag("nav_tab_photos")
                                )
                                NavigationRailItem(
                                    selected = currentTab == GalleryTab.ALBUMS,
                                    onClick = {
                                        currentTab = GalleryTab.ALBUMS
                                        viewModel.clearSelection()
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (currentTab == GalleryTab.ALBUMS) Icons.Filled.Folder else Icons.Outlined.Folder,
                                            contentDescription = null
                                        )
                                    },
                                    label = { Text(stringResource(R.string.tab_albums)) },
                                    modifier = Modifier.testTag("nav_tab_albums")
                                )
                            }

                            mainContent(Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                } else {
                    Scaffold(
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                        bottomBar = {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                tonalElevation = 0.dp
                            ) {
                                NavigationBarItem(
                                    selected = currentTab == GalleryTab.PHOTOS,
                                    onClick = {
                                        currentTab = GalleryTab.PHOTOS
                                        viewModel.clearSelection()
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (currentTab == GalleryTab.PHOTOS) Icons.Filled.PhotoLibrary else Icons.Outlined.PhotoLibrary,
                                            contentDescription = null
                                        )
                                    },
                                    label = { Text(stringResource(R.string.tab_photos)) },
                                    modifier = Modifier.testTag("nav_tab_photos")
                                )
                                NavigationBarItem(
                                    selected = currentTab == GalleryTab.ALBUMS,
                                    onClick = {
                                        currentTab = GalleryTab.ALBUMS
                                        viewModel.clearSelection()
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (currentTab == GalleryTab.ALBUMS) Icons.Filled.Folder else Icons.Outlined.Folder,
                                            contentDescription = null
                                        )
                                    },
                                    label = { Text(stringResource(R.string.tab_albums)) },
                                    modifier = Modifier.testTag("nav_tab_albums")
                                )
                            }
                        }
                    ) { innerPadding ->
                        mainContent(
                            Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        )
                    }
                }
            }

            // Full-Screen Overlays
            when (val overlay = activeOverlay) {
                GalleryOverlay.None -> Unit

                is GalleryOverlay.Detail -> {
                    val item = allMedia.firstOrNull { it.itemKey == overlay.itemKey }
                        ?: trashedMedia.firstOrNull { it.itemKey == overlay.itemKey }
                    if (item == null) {
                        activeOverlay = GalleryOverlay.None
                    } else {
                        PhotoDetailScreen(
                            item = item,
                            onBack = { activeOverlay = GalleryOverlay.None },
                            onEditImage = { activeOverlay = GalleryOverlay.Editor(item.itemKey) },
                            onShare = {
                                if (!PhotoStorageHelper.shareMediaItems(context, listOf(item))) {
                                    viewModel.showMessage("Could not share selected item.")
                                }
                            },
                            onToggleFavorite = { viewModel.toggleFavorite(item) },
                            onRenameAndMove = { title, album ->
                                viewModel.renameAndMove(item, title, album)
                            },
                            onMoveToTrash = {
                                viewModel.moveToTrash(listOf(item)) {
                                    activeOverlay = GalleryOverlay.None
                                }
                            },
                            onSetWallpaper = { target ->
                                coroutineScope.launch {
                                    val ok = PhotoStorageHelper.setItemAsWallpaper(context, item, target)
                                    viewModel.showMessage(
                                        if (ok) "Wallpaper set (${target.label})."
                                        else "Could not set wallpaper for this photo."
                                    )
                                }
                            },
                            onRestoreFromTrash = {
                                viewModel.restoreFromTrash(listOf(item)) {
                                    activeOverlay = GalleryOverlay.None
                                }
                            },
                            onDeletePermanently = {
                                viewModel.permanentlyDeleteItems(listOf(item)) {
                                    activeOverlay = GalleryOverlay.None
                                }
                            }
                        )
                    }
                }

                is GalleryOverlay.ExternalDetail -> {
                    val item = overlay.item
                    PhotoDetailScreen(
                        item = item,
                        onBack = { activeOverlay = GalleryOverlay.None },
                        onEditImage = {},
                        onShare = {
                            if (!PhotoStorageHelper.shareMediaItems(context, listOf(item))) {
                                viewModel.showMessage("Could not share selected item.")
                            }
                        },
                        onToggleFavorite = { viewModel.toggleFavorite(item) },
                        onRenameAndMove = { _, _ -> },
                        onMoveToTrash = { activeOverlay = GalleryOverlay.None },
                        onSetWallpaper = { target ->
                            coroutineScope.launch {
                                val ok = PhotoStorageHelper.setItemAsWallpaper(context, item, target)
                                viewModel.showMessage(
                                    if (ok) "Wallpaper set (${target.label})."
                                    else "Could not set wallpaper for this photo."
                                )
                            }
                        }
                    )
                }

                is GalleryOverlay.Editor -> {
                    val item = allMedia.firstOrNull { it.itemKey == overlay.itemKey }
                    if (item == null) {
                        activeOverlay = GalleryOverlay.None
                    } else {
                        PhotoEditorScreen(
                            item = item,
                            saving = busy,
                            onBack = { activeOverlay = GalleryOverlay.Detail(item.itemKey) },
                            onSave = { sourceBmp, params, saveAsCopy ->
                                viewModel.saveEditedPhoto(
                                    original = item,
                                    sourceBitmap = sourceBmp,
                                    params = params,
                                    saveAsCopy = saveAsCopy,
                                    onComplete = { savedKey ->
                                        activeOverlay = GalleryOverlay.Detail(savedKey)
                                    }
                                )
                            }
                        )
                    }
                }

                is GalleryOverlay.Album -> {
                    val albumItems = remember(allMedia, overlay.albumName) {
                        allMedia.filter { it.albumName == overlay.albumName }
                    }
                    AlbumDetailScreen(
                        albumName = overlay.albumName,
                        items = albumItems,
                        showAddButton = true,
                        onBack = { activeOverlay = GalleryOverlay.None },
                        onItemClick = handleItemOpen,
                        onAddToAlbumClick = {
                            importTargetAlbum = overlay.albumName
                            showAddDialog = true
                        }
                    )
                }

                GalleryOverlay.Favorites -> {
                    AlbumDetailScreen(
                        albumName = "Favorites",
                        items = favoriteMedia,
                        showAddButton = false,
                        onBack = { activeOverlay = GalleryOverlay.None },
                        onItemClick = handleItemOpen,
                        onAddToAlbumClick = {}
                    )
                }

                GalleryOverlay.Videos -> {
                    AlbumDetailScreen(
                        albumName = "Videos",
                        items = videoMedia,
                        showAddButton = true,
                        onBack = { activeOverlay = GalleryOverlay.None },
                        onItemClick = handleItemOpen,
                        onAddToAlbumClick = {
                            importTargetAlbum = "Videos"
                            showAddDialog = true
                        }
                    )
                }

                GalleryOverlay.Trash -> {
                    TrashScreen(
                        trashedItems = trashedMedia,
                        selectedKeys = selectedKeys,
                        onBack = {
                            viewModel.clearSelection()
                            activeOverlay = GalleryOverlay.None
                        },
                        onItemClick = { item ->
                            if (selectedKeys.isNotEmpty()) {
                                viewModel.toggleSelection(item.itemKey)
                            } else {
                                activeOverlay = GalleryOverlay.Detail(item.itemKey)
                            }
                        },
                        onItemLongClick = { item -> viewModel.toggleSelection(item.itemKey) },
                        onClearSelection = viewModel::clearSelection,
                        onRestoreSelected = {
                            val picked = trashedMedia.filter { it.itemKey in selectedKeys }
                            viewModel.restoreFromTrash(picked)
                        },
                        onDeleteSelectedPermanently = {
                            val picked = trashedMedia.filter { it.itemKey in selectedKeys }
                            viewModel.permanentlyDeleteItems(picked)
                        },
                        onEmptyTrash = viewModel::emptyTrash
                    )
                }
            }
        }

        // Add Media & Storage Dialog
        if (showAddDialog) {
            AlertDialog(
                onDismissRequest = { showAddDialog = false },
                title = { Text("Add Photos & Videos") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                showAddDialog = false
                                launchStoragePermission()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("dialog_allow_storage_btn")
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.connect_storage))
                        }
                        OutlinedButton(
                            onClick = {
                                showAddDialog = false
                                launchPickMedia()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("pick_media_device_button")
                        ) {
                            Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.pick_from_device))
                        }
                        OutlinedButton(
                            onClick = {
                                showAddDialog = false
                                launchCamera()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("take_camera_photo_button")
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.take_photo))
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { showAddDialog = false }) {
                        Text("Close")
                    }
                }
            )
        }

        // Move Selected Items to Album Dialog
        if (showMoveAlbumDialog) {
            var targetAlbum by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showMoveAlbumDialog = false },
                title = { Text("Move to Album") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = targetAlbum,
                            onValueChange = { targetAlbum = it.take(40) },
                            label = { Text("Album name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        albums.take(5).forEach { album ->
                            OutlinedButton(
                                onClick = {
                                    viewModel.moveSelectedToAlbum(album.name)
                                    showMoveAlbumDialog = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(album.name)
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (targetAlbum.isNotBlank()) {
                                viewModel.moveSelectedToAlbum(targetAlbum.trim())
                                showMoveAlbumDialog = false
                            }
                        },
                        enabled = targetAlbum.isNotBlank()
                    ) {
                        Text("Move")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showMoveAlbumDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        if (showStorageSheet) {
            PhoneStorageSheet(
                linkedFolders = linkedFolders,
                storageStats = storageStats,
                cameraGranted = cameraGranted,
                notificationsGranted = notificationsGranted,
                onDismiss = { showStorageSheet = false },
                onConnectPresetFolder = { subPath ->
                    launchFolderPickerForSubPath(subPath)
                },
                onRemoveFolder = viewModel::removeLinkedFolder,
                onRefreshNow = {
                    viewModel.refreshDeviceStorage(showToast = true)
                },
                onRequestCameraPermission = {
                    if (cameraGranted) {
                        PhotoStorageHelper.openSystemAppSettings(context)
                    } else {
                        pendingCameraCapture = false
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                onRequestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsGranted) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        PhotoStorageHelper.openSystemAppSettings(context)
                    }
                },
                onOpenSystemSettings = {
                    PhotoStorageHelper.openSystemAppSettings(context)
                }
            )
        }

        if (showUpdateDialog) {
            AppUpdateDialog(
                settings = updateSettings,
                updateState = updateState,
                onDismiss = {
                    val available = updateState as? AppUpdateState.UpdateAvailable
                    if (available != null) {
                        viewModel.dismissAvailableUpdate(available.latestVersion)
                    }
                    showUpdateDialog = false
                },
                onCheckUpdates = viewModel::checkForUpdates,
                onToggleAutoCheck = viewModel::setAutoUpdateCheck,
                onOpenDownloadUrl = { targetUrl ->
                    if (!AppUpdateManager.openExternalUpdateUrl(context, targetUrl)) {
                        viewModel.showMessage("Could not open browser for update download.")
                    }
                }
            )
        }
    }
}
