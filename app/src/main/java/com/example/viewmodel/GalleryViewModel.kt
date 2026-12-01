package com.example.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AppUpdateManager
import com.example.data.AppUpdateState
import com.example.data.GalleryRepository
import com.example.data.PhotoStorageHelper
import com.example.data.ThemePreferences
import com.example.data.UpdateSettings
import com.example.model.AlbumSummary
import com.example.model.AppThemeMode
import com.example.model.DeviceStorageStats
import com.example.model.GalleryItem
import com.example.model.GalleryViewMode
import com.example.model.LinkedFolder
import com.example.model.MediaFilterType
import com.example.model.PhotoEditParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GalleryViewModel(
    private val repository: GalleryRepository,
    private val themePreferences: ThemePreferences,
    private val appUpdateManager: AppUpdateManager
) : ViewModel() {

    val themeMode: StateFlow<AppThemeMode> = themePreferences.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppThemeMode.SYSTEM)

    val updateSettings: StateFlow<UpdateSettings> = appUpdateManager.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UpdateSettings())

    private val _updateState = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val updateState: StateFlow<AppUpdateState> = _updateState.asStateFlow()

    val allMedia: StateFlow<List<GalleryItem>> = repository.allMedia
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val trashedMedia: StateFlow<List<GalleryItem>> = repository.trashedMedia
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val linkedFolders: StateFlow<List<LinkedFolder>> = repository.linkedFolders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val customAlbums: StateFlow<List<String>> = repository.customAlbumNames
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _mediaFilter = MutableStateFlow(MediaFilterType.ALL)
    val mediaFilter: StateFlow<MediaFilterType> = _mediaFilter.asStateFlow()

    private val _viewMode = MutableStateFlow(GalleryViewMode.GRID)
    val viewMode: StateFlow<GalleryViewMode> = _viewMode.asStateFlow()

    private val _selectedKeys = MutableStateFlow<Set<String>>(emptySet())
    val selectedKeys: StateFlow<Set<String>> = _selectedKeys.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _storageStats = MutableStateFlow(DeviceStorageStats())
    val storageStats: StateFlow<DeviceStorageStats> = _storageStats.asStateFlow()

    init {
        refreshStorageStats()
        viewModelScope.launch {
            repository.syncPersistedFolderPermissions()
        }
        viewModelScope.launch {
            val currentSettings = appUpdateManager.settingsFlow.first()
            val sixHoursMs = 6 * 60 * 60 * 1000L
            val shouldAutoCheck = currentSettings.autoCheckEnabled &&
                currentSettings.githubRepo.isNotBlank() &&
                (System.currentTimeMillis() - currentSettings.lastCheckedAtMs) > sixHoursMs
            if (shouldAutoCheck) {
                _updateState.value = AppUpdateState.Checking
                _updateState.value = appUpdateManager.checkLatestRelease(
                    rawRepo = currentSettings.githubRepo,
                    currentVersion = BuildConfig.VERSION_NAME
                )
            }
        }
        // Automatically re-scan linked Android storage folders whenever the list changes
        viewModelScope.launch {
            repository.linkedFolders.collectLatest { folders ->
                _busy.value = true
                repository.refreshDeviceStorage(folders)
                refreshStorageStats()
                _busy.value = false
            }
        }
    }

    val filteredMedia: StateFlow<List<GalleryItem>> = combine(
        allMedia,
        searchQuery,
        mediaFilter
    ) { items, query, filter ->
        val q = query.trim().lowercase()
        items.filter { item ->
            val matchesType = when (filter) {
                MediaFilterType.ALL -> true
                MediaFilterType.PHOTOS -> !item.isVideoItem()
                MediaFilterType.VIDEOS -> item.isVideoItem()
            }
            val matchesQuery = q.isBlank() ||
                item.title.lowercase().contains(q) ||
                item.albumName.lowercase().contains(q)
            matchesType && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val videoMedia: StateFlow<List<GalleryItem>> = allMedia
        .map { items -> items.filter { it.isVideoItem() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val favoriteMedia: StateFlow<List<GalleryItem>> = allMedia
        .map { items -> items.filter { it.favorite } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val albums: StateFlow<List<AlbumSummary>> = combine(
        allMedia,
        customAlbums
    ) { items, savedNames ->
        val grouped = items.groupBy { it.albumName.ifBlank { "Camera" } }
        val allNames = (grouped.keys + savedNames).distinct()
        val summaries = allNames.map { name ->
            val groupItems = grouped[name].orEmpty()
            AlbumSummary(
                name = name,
                itemCount = groupItems.size,
                coverItem = groupItems.firstOrNull()
            )
        }.sortedWith(compareByDescending<AlbumSummary> { it.itemCount }.thenBy { it.name })

        if (summaries.isEmpty()) {
            listOf(AlbumSummary(name = "Camera", itemCount = 0, coverItem = null))
        } else {
            summaries
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showMessage(message: String) {
        _statusMessage.value = message
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setMediaFilter(filter: MediaFilterType) {
        _mediaFilter.value = filter
    }

    fun setViewMode(mode: GalleryViewMode) {
        _viewMode.value = mode
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            themePreferences.setThemeMode(mode)
        }
    }

    fun setAutoUpdateCheck(enabled: Boolean) {
        viewModelScope.launch {
            appUpdateManager.setAutoCheckEnabled(enabled)
        }
    }

    fun checkForUpdates(rawRepoInput: String) {
        viewModelScope.launch {
            val savedRepo = appUpdateManager.saveRepo(rawRepoInput)
            if (savedRepo.isBlank()) {
                _updateState.value = AppUpdateState.NeedsRepoConfig
                return@launch
            }
            _updateState.value = AppUpdateState.Checking
            _updateState.value = appUpdateManager.checkLatestRelease(
                rawRepo = savedRepo,
                currentVersion = BuildConfig.VERSION_NAME
            )
        }
    }

    fun dismissAvailableUpdate(version: String) {
        viewModelScope.launch {
            appUpdateManager.setDismissedVersion(version)
        }
    }

    fun cycleThemeMode() {
        val next = when (themeMode.value) {
            AppThemeMode.SYSTEM -> AppThemeMode.LIGHT
            AppThemeMode.LIGHT -> AppThemeMode.DARK
            AppThemeMode.DARK -> AppThemeMode.SYSTEM
        }
        setThemeMode(next)
        _statusMessage.value = "Theme: ${next.label}"
    }

    fun toggleSelection(key: String) {
        val current = _selectedKeys.value
        _selectedKeys.value = if (key in current) current - key else current + key
    }

    fun clearSelection() {
        _selectedKeys.value = emptySet()
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            _storageStats.value = withContext(Dispatchers.IO) {
                PhotoStorageHelper.getDeviceStorageStats()
            }
        }
    }

    fun refreshDeviceStorage(showToast: Boolean = false) {
        viewModelScope.launch {
            _busy.value = true
            val count = repository.refreshDeviceStorage(linkedFolders.value)
            refreshStorageStats()
            _busy.value = false
            if (showToast) {
                _statusMessage.value = if (count == 0 && linkedFolders.value.isEmpty()) {
                    "Connect a phone folder (e.g. DCIM) to auto-scan all photos & videos."
                } else {
                    "Auto-scanned $count item(s) from phone storage."
                }
            }
        }
    }

    fun onStorageFolderGranted(treeUri: Uri) {
        viewModelScope.launch {
            _busy.value = true
            val folder = repository.linkStorageFolder(treeUri)
            _busy.value = false
            _statusMessage.value = "Connected \"${folder.displayName}\" — auto-loading photos & videos."
        }
    }

    fun removeLinkedFolder(treeUri: String) {
        viewModelScope.launch {
            repository.removeLinkedFolder(treeUri)
            _statusMessage.value = "Folder disconnected."
        }
    }

    fun importMedia(uris: List<Uri>, targetAlbum: String = "Camera") {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _busy.value = true
            val count = repository.importUris(uris, targetAlbum)
            refreshStorageStats()
            _busy.value = false
            _statusMessage.value = if (count > 0) {
                "Added $count item(s) to $targetAlbum."
            } else {
                "Could not add selected files."
            }
        }
    }

    fun toggleFavorite(item: GalleryItem) {
        viewModelScope.launch {
            repository.toggleFavorite(item)
        }
    }

    fun renameAndMove(item: GalleryItem, newTitle: String, newAlbum: String) {
        viewModelScope.launch {
            val updated = repository.renameAndMove(item, newTitle, newAlbum)
            _statusMessage.value = if (updated) {
                "Details saved."
            } else {
                "Device storage files keep their original folder name."
            }
        }
    }

    fun moveSelectedToAlbum(albumName: String) {
        val selectedItems = allMedia.value.filter { it.itemKey in _selectedKeys.value }
        if (selectedItems.isEmpty()) return
        viewModelScope.launch {
            val moved = repository.moveItemsToAlbum(selectedItems, albumName)
            clearSelection()
            _statusMessage.value = if (moved > 0) {
                "Moved $moved item(s) to \"$albumName\"."
            } else {
                "External device folder files stay in their phone folder."
            }
        }
    }

    fun createAlbum(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            repository.createAlbum(clean)
            _statusMessage.value = "Created album \"$clean\"."
        }
    }

    fun moveToTrash(items: List<GalleryItem>, onDone: () -> Unit = {}) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val count = repository.moveToTrash(items)
            clearSelection()
            _statusMessage.value = if (count == 1) {
                "Moved to Trash (kept until you delete it)."
            } else {
                "Moved $count items to Trash."
            }
            if (count > 0) onDone()
        }
    }

    fun restoreFromTrash(items: List<GalleryItem>, onDone: () -> Unit = {}) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val count = repository.restoreFromTrash(items)
            clearSelection()
            _statusMessage.value = if (count == 1) {
                "Restored to gallery."
            } else {
                "Restored $count items to gallery."
            }
            if (count > 0) onDone()
        }
    }

    fun permanentlyDeleteItems(items: List<GalleryItem>, onDone: () -> Unit = {}) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val deleted = repository.permanentlyDeleteItems(items)
            clearSelection()
            refreshStorageStats()
            _statusMessage.value = when {
                deleted == 1 -> "Permanently deleted."
                deleted > 1 -> "Permanently deleted $deleted items."
                else -> "Could not delete read-only device file."
            }
            if (deleted > 0) onDone()
        }
    }

    fun emptyTrash() {
        val items = trashedMedia.value
        if (items.isEmpty()) return
        viewModelScope.launch {
            val deleted = repository.emptyTrash(items)
            clearSelection()
            refreshStorageStats()
            _statusMessage.value = if (deleted > 0) {
                "Trash emptied ($deleted item(s) permanently deleted)."
            } else {
                "Could not delete read-only device files."
            }
        }
    }

    fun saveEditedPhoto(
        original: GalleryItem,
        sourceBitmap: Bitmap,
        params: PhotoEditParams,
        saveAsCopy: Boolean,
        onComplete: (String) -> Unit
    ) {
        viewModelScope.launch {
            _busy.value = true
            try {
                val resultingKey = repository.saveEditedPhoto(original, sourceBitmap, params, saveAsCopy)
                refreshStorageStats()
                _busy.value = false
                _statusMessage.value = if (saveAsCopy || original.localDbId == null) {
                    "Edited copy saved to gallery."
                } else {
                    "Changes saved."
                }
                onComplete(resultingKey)
            } catch (e: Exception) {
                _busy.value = false
                _statusMessage.value = e.localizedMessage ?: "Failed to save edited photo."
            }
        }
    }
}
