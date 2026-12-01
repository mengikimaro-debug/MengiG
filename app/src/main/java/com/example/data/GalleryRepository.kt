package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import com.example.model.GalleryItem
import com.example.model.LinkedFolder
import com.example.model.PhotoEditParams
import com.example.model.PhotoFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class GalleryRepository(
    private val context: Context,
    private val dao: MediaDao
) {
    private val scannedDeviceItems = MutableStateFlow<List<GalleryItem>>(emptyList())

    val linkedFolders: Flow<List<LinkedFolder>> = dao.observeLinkedFolders()
        .map { list -> list.map { it.toDomain() } }

    val customAlbumNames: Flow<List<String>> = dao.observeCustomAlbums()
        .map { list -> list.map { it.name } }

    private val combinedItems: Flow<List<GalleryItem>> = combine(
        dao.observeAllMedia(),
        scannedDeviceItems,
        dao.observeFavoriteKeys(),
        dao.observeTrashedItems()
    ) { localEntities, deviceItems, favKeys, trashedEntities ->
        val favSet = favKeys.toSet()
        val trashedMap = trashedEntities.associate { it.itemKey to it.trashedAtMs }

        val localDomain = localEntities.map { entity ->
            val key = "local_${entity.id}"
            entity.toDomain(
                isFavoriteOverride = key in favSet,
                trashedAtMs = trashedMap[key]
            )
        }
        val deviceDomain = deviceItems.map { item ->
            item.copy(
                favorite = item.itemKey in favSet,
                trashedAtMs = trashedMap[item.itemKey]
            )
        }
        localDomain + deviceDomain
    }

    val allMedia: Flow<List<GalleryItem>> = combinedItems.map { items ->
        items.filterNot { it.isTrashed() }
            .sortedByDescending { it.createdAtMs }
    }

    val trashedMedia: Flow<List<GalleryItem>> = combinedItems.map { items ->
        items.filter { it.isTrashed() }
            .sortedByDescending { it.trashedAtMs ?: 0L }
    }

    suspend fun linkStorageFolder(treeUri: Uri): LinkedFolder {
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        } catch (_: SecurityException) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
        }
        val name = PhotoStorageHelper.resolveTreeDisplayName(treeUri)
        val entity = LinkedFolderEntity(
            treeUri = treeUri.toString(),
            displayName = name,
            addedAtMs = System.currentTimeMillis()
        )
        dao.insertLinkedFolder(entity)
        return entity.toDomain()
    }

    suspend fun removeLinkedFolder(treeUri: String) {
        try {
            context.contentResolver.releasePersistableUriPermission(
                Uri.parse(treeUri),
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
        }
        dao.deleteLinkedFolder(treeUri)
    }

    suspend fun syncPersistedFolderPermissions() {
        withContext(Dispatchers.IO) {
            try {
                val persisted = context.contentResolver.persistedUriPermissions
                for (perm in persisted) {
                    if (perm.isReadPermission) {
                        val uri = perm.uri
                        val name = PhotoStorageHelper.resolveTreeDisplayName(uri)
                        dao.insertLinkedFolder(
                            LinkedFolderEntity(
                                treeUri = uri.toString(),
                                displayName = name,
                                addedAtMs = perm.persistedTime
                            )
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    suspend fun refreshDeviceStorage(folders: List<LinkedFolder>): Int {
        val mediaStoreItems = PhotoStorageHelper.scanMediaStore(context)
        val safItems = if (folders.isNotEmpty()) {
            PhotoStorageHelper.scanLinkedFolders(context, folders)
        } else {
            emptyList()
        }

        // Deduplicate by normalized (title + sizeBytes + mediaType) so SAF and MediaStore don't duplicate items
        val seenSignatures = HashSet<String>(safItems.size + mediaStoreItems.size)
        val merged = ArrayList<GalleryItem>(safItems.size + mediaStoreItems.size)

        for (item in safItems) {
            val sig = "${item.mediaType}|${item.title.lowercase()}|${item.sizeBytes}"
            if (seenSignatures.add(sig)) {
                merged.add(item)
            }
        }
        for (item in mediaStoreItems) {
            val sig = "${item.mediaType}|${item.title.lowercase()}|${item.sizeBytes}"
            if (seenSignatures.add(sig)) {
                merged.add(item)
            }
        }

        val sorted = merged.sortedByDescending { it.createdAtMs }
        scannedDeviceItems.value = sorted
        return sorted.size
    }

    suspend fun importUris(uris: List<Uri>, targetAlbum: String): Int {
        var added = 0
        val cleanAlbum = targetAlbum.trim().ifBlank { "Camera" }
        dao.insertAlbum(AlbumEntity(name = cleanAlbum))
        for (uri in uris) {
            try {
                val saved = PhotoStorageHelper.importUriToLocal(context, uri)
                dao.insertMedia(
                    MediaItemEntity(
                        title = saved.title,
                        albumName = cleanAlbum,
                        localFileName = saved.localFileName,
                        thumbnailFileName = saved.thumbnailFileName,
                        mediaType = saved.mediaType,
                        durationMs = saved.durationMs,
                        widthPx = saved.widthPx,
                        heightPx = saved.heightPx,
                        sizeBytes = saved.sizeBytes,
                        favorite = false,
                        filterApplied = PhotoFilter.ORIGINAL.displayName,
                        createdAtMs = System.currentTimeMillis()
                    )
                )
                added++
            } catch (_: Exception) {
            }
        }
        return added
    }

    suspend fun toggleFavorite(item: GalleryItem) {
        val nextFav = !item.favorite
        if (nextFav) {
            dao.insertFavoriteKey(FavoriteKeyEntity(itemKey = item.itemKey))
        } else {
            dao.deleteFavoriteKey(item.itemKey)
        }
        item.localDbId?.let { dbId ->
            dao.updateFavorite(dbId, nextFav)
        }
    }

    suspend fun renameAndMove(item: GalleryItem, newTitle: String, newAlbum: String): Boolean {
        val dbId = item.localDbId ?: return false
        val cleanAlbum = newAlbum.trim().ifBlank { "Camera" }
        dao.insertAlbum(AlbumEntity(name = cleanAlbum))
        dao.updateTitleAndAlbum(dbId, newTitle.trim().ifBlank { "Photo" }, cleanAlbum)
        return true
    }

    suspend fun moveItemsToAlbum(items: List<GalleryItem>, targetAlbum: String): Int {
        val cleanAlbum = targetAlbum.trim().ifBlank { "Camera" }
        dao.insertAlbum(AlbumEntity(name = cleanAlbum))
        var moved = 0
        items.forEach { item ->
            item.localDbId?.let { id ->
                dao.updateAlbum(id, cleanAlbum)
                moved++
            }
        }
        return moved
    }

    suspend fun createAlbum(name: String) {
        val clean = name.trim()
        if (clean.isNotBlank()) {
            dao.insertAlbum(AlbumEntity(name = clean))
        }
    }

    suspend fun moveToTrash(items: List<GalleryItem>): Int {
        if (items.isEmpty()) return 0
        val now = System.currentTimeMillis()
        items.forEach { item ->
            dao.insertTrashedItem(
                TrashedItemEntity(
                    itemKey = item.itemKey,
                    trashedAtMs = now
                )
            )
        }
        return items.size
    }

    suspend fun restoreFromTrash(items: List<GalleryItem>): Int {
        if (items.isEmpty()) return 0
        items.forEach { item ->
            dao.deleteTrashedItem(item.itemKey)
        }
        return items.size
    }

    suspend fun permanentlyDeleteItems(items: List<GalleryItem>): Int = withContext(Dispatchers.IO) {
        var deletedCount = 0
        items.forEach { item ->
            if (item.localDbId != null) {
                PhotoStorageHelper.deleteLocalFiles(context, item)
                dao.deleteMediaById(item.localDbId)
                dao.deleteFavoriteKey(item.itemKey)
                dao.deleteTrashedItem(item.itemKey)
                deletedCount++
            } else if (!item.contentUri.isNullOrBlank()) {
                val ok = PhotoStorageHelper.deleteDeviceDocument(context, item.contentUri)
                if (ok) {
                    dao.deleteFavoriteKey(item.itemKey)
                    dao.deleteTrashedItem(item.itemKey)
                    scannedDeviceItems.value = scannedDeviceItems.value.filterNot { it.itemKey == item.itemKey }
                    deletedCount++
                }
            }
        }
        deletedCount
    }

    suspend fun emptyTrash(currentTrashed: List<GalleryItem>): Int {
        val deleted = permanentlyDeleteItems(currentTrashed)
        if (deleted == currentTrashed.size) {
            dao.clearAllTrashedItems()
        }
        return deleted
    }

    suspend fun saveEditedPhoto(
        original: GalleryItem,
        sourceBitmap: Bitmap,
        params: PhotoEditParams,
        saveAsCopy: Boolean
    ): String {
        val editedBitmap = withContext(Dispatchers.Default) {
            PhotoStorageHelper.applyPhotoEdits(sourceBitmap, params)
        }
        val createNewLocalRecord = saveAsCopy || original.localDbId == null
        val saved = PhotoStorageHelper.saveBitmapLocally(
            context = context,
            bitmap = editedBitmap,
            suggestedTitle = if (createNewLocalRecord) "${original.title} (Edited)" else original.title
        )
        withContext(Dispatchers.IO) {
            PhotoStorageHelper.saveBitmapToSystemMediaStore(
                context = context,
                bitmap = editedBitmap,
                title = saved.title
            )
        }
        return if (createNewLocalRecord) {
            val newId = dao.insertMedia(
                MediaItemEntity(
                    title = "${original.title} (Edited)".take(100),
                    albumName = original.albumName.ifBlank { "Edited" },
                    localFileName = saved.localFileName,
                    thumbnailFileName = saved.thumbnailFileName,
                    mediaType = "image",
                    durationMs = 0L,
                    widthPx = saved.widthPx,
                    heightPx = saved.heightPx,
                    sizeBytes = saved.sizeBytes,
                    favorite = original.favorite,
                    filterApplied = params.filter.displayName,
                    createdAtMs = System.currentTimeMillis()
                )
            )
            "local_$newId"
        } else {
            withContext(Dispatchers.IO) {
                PhotoStorageHelper.getLocalPhotoFile(context, original.localFileName)?.delete()
            }
            dao.updateEditedFile(
                id = original.localDbId,
                localFileName = saved.localFileName,
                thumbnailFileName = saved.thumbnailFileName,
                filterApplied = params.filter.displayName,
                widthPx = saved.widthPx,
                heightPx = saved.heightPx,
                sizeBytes = saved.sizeBytes
            )
            original.itemKey
        }
    }
}
