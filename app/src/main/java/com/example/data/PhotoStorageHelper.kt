package com.example.data

import android.app.WallpaperManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.model.CropAspect
import com.example.model.DeviceStorageStats
import com.example.model.GalleryItem
import com.example.model.LinkedFolder
import com.example.model.PhotoEditParams
import com.example.model.PhotoFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.min
import kotlin.math.roundToInt

data class SavedLocalMedia(
    val title: String,
    val localFileName: String,
    val thumbnailFileName: String,
    val mediaType: String,
    val durationMs: Long,
    val widthPx: Int,
    val heightPx: Int,
    val sizeBytes: Long
)

enum class WallpaperTarget(val label: String) {
    HOME("Home Screen"),
    LOCK("Lock Screen"),
    BOTH("Home & Lock Screen")
}

object PhotoStorageHelper {
    private const val PHOTOS_DIR = "photos"
    private const val VIDEOS_DIR = "videos"
    private const val CAMERA_CACHE_DIR = "camera"
    private const val MAX_LOCAL_EDGE = 1920
    private const val MAX_SCAN_DEPTH = 8
    private const val MAX_SCANNED_ITEMS = 3000

    fun getDefaultStorageInitialUri(): Uri? = getInitialUriForFolder("DCIM")

    fun getInitialUriForFolder(subPath: String): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        return try {
            val clean = subPath.trim('/')
            val docId = if (clean.isBlank()) "primary:" else "primary:$clean"
            DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", docId)
        } catch (_: Exception) {
            null
        }
    }

    fun getDeviceStorageStats(): DeviceStorageStats {
        return try {
            val stat = StatFs(Environment.getDataDirectory().path)
            val total = stat.totalBytes
            val free = stat.availableBytes
            val used = (total - free).coerceAtLeast(0L)
            DeviceStorageStats(totalBytes = total, usedBytes = used, freeBytes = free)
        } catch (_: Exception) {
            DeviceStorageStats()
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.1f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    fun resolveTreeDisplayName(treeUri: Uri): String {
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val cleaned = docId.substringAfter(':', docId).trim('/')
            when {
                cleaned.isBlank() -> "Internal Storage"
                cleaned.contains('/') -> cleaned.substringAfterLast('/')
                else -> cleaned
            }
        } catch (_: Exception) {
            "Phone Folder"
        }
    }

    suspend fun scanLinkedFolders(
        context: Context,
        folders: List<LinkedFolder>
    ): List<GalleryItem> = withContext(Dispatchers.IO) {
        val collected = mutableListOf<GalleryItem>()
        for (folder in folders) {
            if (collected.size >= MAX_SCANNED_ITEMS) break
            try {
                val treeUri = Uri.parse(folder.treeUri)
                val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
                scanDocumentTreeRecursive(
                    context = context,
                    treeUri = treeUri,
                    parentDocId = rootDocId,
                    currentAlbumName = folder.displayName.ifBlank { "Phone Storage" },
                    depth = 0,
                    out = collected
                )
            } catch (_: Exception) {
                // Folder permission may have been revoked or removed by user
            }
        }
        collected.sortedByDescending { it.createdAtMs }
    }

    private fun scanDocumentTreeRecursive(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        currentAlbumName: String,
        depth: Int,
        out: MutableList<GalleryItem>
    ) {
        if (depth > MAX_SCAN_DEPTH || out.size >= MAX_SCANNED_ITEMS) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE
        )
        try {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

                while (cursor.moveToNext() && out.size < MAX_SCANNED_ITEMS) {
                    val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                    val displayName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                    val mimeType = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                    val lastModified = if (modIdx >= 0) cursor.getLong(modIdx) else 0L
                    val sizeBytes = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L

                    // Skip hidden system folders/files and app cache directories
                    if (displayName.startsWith(".") ||
                        displayName.equals("Android", ignoreCase = true) ||
                        displayName.equals("cache", ignoreCase = true)
                    ) continue

                    when {
                        mimeType == DocumentsContract.Document.MIME_TYPE_DIR -> {
                            val subAlbum = displayName.ifBlank { currentAlbumName }
                            scanDocumentTreeRecursive(
                                context = context,
                                treeUri = treeUri,
                                parentDocId = docId,
                                currentAlbumName = subAlbum,
                                depth = depth + 1,
                                out = out
                            )
                        }

                        mimeType.startsWith("image/", ignoreCase = true) ||
                            mimeType.startsWith("video/", ignoreCase = true) -> {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            val uriStr = docUri.toString()
                            val isVideo = mimeType.startsWith("video/", ignoreCase = true)
                            out.add(
                                GalleryItem(
                                    itemKey = "saf_$uriStr",
                                    localDbId = null,
                                    contentUri = uriStr,
                                    title = displayName.substringBeforeLast('.').ifBlank {
                                        if (isVideo) "Video" else "Photo"
                                    },
                                    albumName = currentAlbumName,
                                    localFileName = "",
                                    thumbnailFileName = "",
                                    mediaType = if (isVideo) "video" else "image",
                                    durationMs = 0L,
                                    widthPx = 0,
                                    heightPx = 0,
                                    sizeBytes = sizeBytes,
                                    favorite = false,
                                    filterApplied = PhotoFilter.ORIGINAL.displayName,
                                    createdAtMs = if (lastModified > 0L) lastModified else System.currentTimeMillis()
                                )
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    suspend fun scanMediaStore(context: Context): List<GalleryItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<GalleryItem>()

        val imageCollection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val imageProjection = buildList {
            add(MediaStore.Images.Media._ID)
            add(MediaStore.Images.Media.DISPLAY_NAME)
            add(MediaStore.Images.Media.DATE_MODIFIED)
            add(MediaStore.Images.Media.DATE_ADDED)
            add(MediaStore.Images.Media.SIZE)
            add(MediaStore.Images.Media.WIDTH)
            add(MediaStore.Images.Media.HEIGHT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            }
        }.toTypedArray()

        try {
            context.contentResolver.query(
                imageCollection,
                imageProjection,
                null,
                null,
                "${MediaStore.Images.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(MediaStore.Images.Media._ID)
                val nameIdx = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val modIdx = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                val addIdx = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                val sizeIdx = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
                val wIdx = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val hIdx = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                val bucketIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                } else -1

                while (cursor.moveToNext() && items.size < MAX_SCANNED_ITEMS) {
                    val id = if (idIdx >= 0) cursor.getLong(idIdx) else continue
                    val uri = ContentUris.withAppendedId(imageCollection, id)
                    val displayName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                    val dateSec = when {
                        modIdx >= 0 && cursor.getLong(modIdx) > 0L -> cursor.getLong(modIdx)
                        addIdx >= 0 && cursor.getLong(addIdx) > 0L -> cursor.getLong(addIdx)
                        else -> System.currentTimeMillis() / 1000L
                    }
                    val bucket = if (bucketIdx >= 0) cursor.getString(bucketIdx).orEmpty() else ""
                    items.add(
                        GalleryItem(
                            itemKey = "ms_img_$id",
                            localDbId = null,
                            contentUri = uri.toString(),
                            title = displayName.substringBeforeLast('.').ifBlank { "Photo" },
                            albumName = bucket.ifBlank { "Phone Photos" },
                            localFileName = "",
                            thumbnailFileName = "",
                            mediaType = "image",
                            durationMs = 0L,
                            widthPx = if (wIdx >= 0) cursor.getInt(wIdx) else 0,
                            heightPx = if (hIdx >= 0) cursor.getInt(hIdx) else 0,
                            sizeBytes = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L,
                            favorite = false,
                            filterApplied = PhotoFilter.ORIGINAL.displayName,
                            createdAtMs = dateSec * 1000L
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }

        val videoCollection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val videoProjection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.DATE_MODIFIED)
            add(MediaStore.Video.Media.DATE_ADDED)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.DURATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            }
        }.toTypedArray()

        try {
            context.contentResolver.query(
                videoCollection,
                videoProjection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(MediaStore.Video.Media._ID)
                val nameIdx = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val modIdx = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
                val addIdx = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
                val sizeIdx = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val wIdx = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val hIdx = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val durIdx = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val bucketIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                } else -1

                while (cursor.moveToNext() && items.size < MAX_SCANNED_ITEMS) {
                    val id = if (idIdx >= 0) cursor.getLong(idIdx) else continue
                    val uri = ContentUris.withAppendedId(videoCollection, id)
                    val displayName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                    val dateSec = when {
                        modIdx >= 0 && cursor.getLong(modIdx) > 0L -> cursor.getLong(modIdx)
                        addIdx >= 0 && cursor.getLong(addIdx) > 0L -> cursor.getLong(addIdx)
                        else -> System.currentTimeMillis() / 1000L
                    }
                    val bucket = if (bucketIdx >= 0) cursor.getString(bucketIdx).orEmpty() else ""
                    items.add(
                        GalleryItem(
                            itemKey = "ms_vid_$id",
                            localDbId = null,
                            contentUri = uri.toString(),
                            title = displayName.substringBeforeLast('.').ifBlank { "Video" },
                            albumName = bucket.ifBlank { "Phone Videos" },
                            localFileName = "",
                            thumbnailFileName = "",
                            mediaType = "video",
                            durationMs = if (durIdx >= 0) cursor.getLong(durIdx).coerceAtLeast(0L) else 0L,
                            widthPx = if (wIdx >= 0) cursor.getInt(wIdx) else 0,
                            heightPx = if (hIdx >= 0) cursor.getInt(hIdx) else 0,
                            sizeBytes = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L,
                            favorite = false,
                            filterApplied = PhotoFilter.ORIGINAL.displayName,
                            createdAtMs = dateSec * 1000L
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }

        items.sortedByDescending { it.createdAtMs }
    }

    fun buildExternalGalleryItem(context: Context, uri: Uri, mimeOverride: String? = null): GalleryItem {
        val mime = mimeOverride ?: context.contentResolver.getType(uri).orEmpty()
        val isVideo = mime.startsWith("video/", ignoreCase = true)
        val displayName = resolveDisplayName(context, uri)
        return GalleryItem(
            itemKey = "ext_${uri}",
            localDbId = null,
            contentUri = uri.toString(),
            title = displayName?.substringBeforeLast('.')?.ifBlank { null }
                ?: if (isVideo) "Video" else "Photo",
            albumName = "External",
            localFileName = "",
            thumbnailFileName = "",
            mediaType = if (isVideo) "video" else "image",
            durationMs = 0L,
            widthPx = 0,
            heightPx = 0,
            sizeBytes = 0L,
            favorite = false,
            filterApplied = PhotoFilter.ORIGINAL.displayName,
            createdAtMs = System.currentTimeMillis()
        )
    }

    fun saveBitmapToSystemMediaStore(context: Context, bitmap: Bitmap, title: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        try {
            val cleanName = title.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "mengi_g_${System.currentTimeMillis()}" }
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "$cleanName.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Mengi G")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (_: Exception) {
        }
    }

    fun deleteDeviceDocument(context: Context, uriString: String): Boolean {
        return try {
            val uri = Uri.parse(uriString)
            if (DocumentsContract.isDocumentUri(context, uri)) {
                DocumentsContract.deleteDocument(context.contentResolver, uri)
            } else {
                context.contentResolver.delete(uri, null, null) > 0
            }
        } catch (_: Exception) {
            false
        }
    }

    fun getLocalPhotoFile(context: Context, fileName: String): File? {
        if (fileName.isBlank()) return null
        val file = File(File(context.filesDir, PHOTOS_DIR), fileName)
        return if (file.exists() && file.length() > 0L) file else null
    }

    fun getLocalVideoFile(context: Context, fileName: String): File? {
        if (fileName.isBlank()) return null
        val file = File(File(context.filesDir, VIDEOS_DIR), fileName)
        return if (file.exists() && file.length() > 0L) file else null
    }

    fun deleteLocalFiles(context: Context, item: GalleryItem) {
        if (item.isVideoItem()) {
            getLocalVideoFile(context, item.localFileName)?.delete()
        } else {
            getLocalPhotoFile(context, item.localFileName)?.delete()
        }
        if (item.thumbnailFileName.isNotBlank() && item.thumbnailFileName != item.localFileName) {
            getLocalPhotoFile(context, item.thumbnailFileName)?.delete()
        }
    }

    fun formatDurationMs(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return "%d:%02d".format(minutes, seconds)
    }

    fun createCameraOutputUri(context: Context): Uri {
        val dir = File(context.cacheDir, CAMERA_CACHE_DIR).apply { mkdirs() }
        val file = File(dir, "mg_cam_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    suspend fun importUriToLocal(context: Context, uri: Uri): SavedLocalMedia =
        withContext(Dispatchers.IO) {
            val mimeType = context.contentResolver.getType(uri).orEmpty()
            val displayName = resolveDisplayName(context, uri)
            if (mimeType.startsWith("video/", ignoreCase = true)) {
                importVideoUri(context, uri, displayName)
            } else {
                val decoded = decodeSampledBitmapFromUri(context, uri, MAX_LOCAL_EDGE)
                    ?: error("Could not read the selected image.")
                saveBitmapLocally(context, decoded, displayName)
            }
        }

    private fun importVideoUri(context: Context, uri: Uri, displayName: String?): SavedLocalMedia {
        val videosDir = File(context.filesDir, VIDEOS_DIR).apply { mkdirs() }
        val photosDir = File(context.filesDir, PHOTOS_DIR).apply { mkdirs() }
        val uid = UUID.randomUUID().toString().replace("-", "").take(16)
        val videoFileName = "mg_vid_$uid.mp4"
        val thumbFileName = "mg_thumb_$uid.jpg"
        val outFile = File(videosDir, videoFileName)

        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output)
            }
        } ?: error("Could not read the selected video.")

        val retriever = MediaMetadataRetriever()
        var durationMs = 0L
        var frameBitmap: Bitmap? = null
        try {
            retriever.setDataSource(outFile.absolutePath)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            frameBitmap = retriever.getFrameAtTime(
                if (durationMs > 2000L) 1_000_000L else 0L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            ) ?: retriever.frameAtTime
        } catch (_: Exception) {
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        val thumb = scaleDown(frameBitmap ?: createFallbackVideoThumbnail(), 640)
        FileOutputStream(File(photosDir, thumbFileName)).use { fos ->
            thumb.compress(Bitmap.CompressFormat.JPEG, 85, fos)
        }

        val cleanTitle = displayName?.substringBeforeLast('.')?.take(80)
            ?.ifBlank { null } ?: "Video ${System.currentTimeMillis() % 10000}"

        return SavedLocalMedia(
            title = cleanTitle,
            localFileName = videoFileName,
            thumbnailFileName = thumbFileName,
            mediaType = "video",
            durationMs = durationMs.coerceAtLeast(0L),
            widthPx = thumb.width,
            heightPx = thumb.height,
            sizeBytes = outFile.length()
        )
    }

    suspend fun saveBitmapLocally(
        context: Context,
        bitmap: Bitmap,
        suggestedTitle: String? = null
    ): SavedLocalMedia = withContext(Dispatchers.IO) {
        val photosDir = File(context.filesDir, PHOTOS_DIR).apply { mkdirs() }
        val fileName = "mg_${UUID.randomUUID().toString().replace("-", "").take(16)}.jpg"
        val outFile = File(photosDir, fileName)
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, fos)
        }

        val cleanTitle = suggestedTitle?.substringBeforeLast('.')?.take(80)
            ?.ifBlank { null } ?: "Photo ${System.currentTimeMillis() % 10000}"

        SavedLocalMedia(
            title = cleanTitle,
            localFileName = fileName,
            thumbnailFileName = fileName,
            mediaType = "image",
            durationMs = 0L,
            widthPx = bitmap.width,
            heightPx = bitmap.height,
            sizeBytes = outFile.length()
        )
    }

    suspend fun loadBitmapForItem(context: Context, item: GalleryItem): Bitmap? =
        withContext(Dispatchers.IO) {
            if (!item.contentUri.isNullOrBlank()) {
                val uri = Uri.parse(item.contentUri)
                return@withContext if (item.isVideoItem()) {
                    extractVideoFrameFromUri(context, uri)
                } else {
                    decodeSampledBitmapFromUri(context, uri, MAX_LOCAL_EDGE)
                }
            }
            val file = if (item.isVideoItem()) {
                getLocalPhotoFile(context, item.thumbnailFileName)
            } else {
                getLocalPhotoFile(context, item.localFileName)
            } ?: return@withContext null
            BitmapFactory.decodeFile(file.absolutePath)
        }

    suspend fun extractVideoFrameFromUri(context: Context, uri: Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val frame = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.frameAtTime
                frame?.let { scaleDown(it, 520) }
            } catch (_: Exception) {
                null
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }
        }

    fun buildColorMatrix(params: PhotoEditParams): ColorMatrix {
        val result = ColorMatrix()

        val filterMatrix = when (params.filter) {
            PhotoFilter.ORIGINAL -> ColorMatrix()
            PhotoFilter.VIVID -> ColorMatrix().apply { setSaturation(1.45f) }
            PhotoFilter.GOLDEN -> ColorMatrix(
                floatArrayOf(
                    1.16f, 0.06f, 0f, 0f, 12f,
                    0.02f, 1.06f, 0f, 0f, 6f,
                    0f, 0f, 0.85f, 0f, -6f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            PhotoFilter.SUNSET -> ColorMatrix(
                floatArrayOf(
                    1.22f, 0.08f, 0.02f, 0f, 14f,
                    0.04f, 0.96f, 0.02f, 0f, 2f,
                    0f, 0.05f, 0.92f, 0f, -8f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            PhotoFilter.COOL -> ColorMatrix(
                floatArrayOf(
                    0.90f, 0f, 0.05f, 0f, -6f,
                    0f, 1.04f, 0.05f, 0f, 4f,
                    0.05f, 0.08f, 1.18f, 0f, 12f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            PhotoFilter.EMERALD -> ColorMatrix(
                floatArrayOf(
                    0.88f, 0.04f, 0f, 0f, -6f,
                    0.04f, 1.16f, 0.06f, 0f, 8f,
                    0.02f, 0.08f, 1.05f, 0f, 2f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            PhotoFilter.VINTAGE -> ColorMatrix(
                floatArrayOf(
                    1.08f, 0.25f, 0.12f, 0f, 8f,
                    0.15f, 0.94f, 0.10f, 0f, 6f,
                    0.08f, 0.12f, 0.72f, 0f, 4f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            PhotoFilter.SEPIA -> ColorMatrix(
                floatArrayOf(
                    0.393f, 0.769f, 0.189f, 0f, 0f,
                    0.349f, 0.686f, 0.168f, 0f, 0f,
                    0.272f, 0.534f, 0.131f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            PhotoFilter.CINEMA -> ColorMatrix(
                floatArrayOf(
                    1.12f, 0f, 0f, 0f, -10f,
                    0f, 1.04f, 0.04f, 0f, -6f,
                    0f, 0.06f, 1.14f, 0f, 4f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            PhotoFilter.NOIR -> ColorMatrix().apply {
                setSaturation(0f)
                postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.28f, 0f, 0f, 0f, -26f,
                            0f, 1.28f, 0f, 0f, -26f,
                            0f, 0f, 1.28f, 0f, -26f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            PhotoFilter.FADE -> ColorMatrix(
                floatArrayOf(
                    0.88f, 0.04f, 0.02f, 0f, 22f,
                    0.02f, 0.88f, 0.04f, 0f, 22f,
                    0.02f, 0.04f, 0.90f, 0f, 26f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
        result.postConcat(filterMatrix)

        if (params.saturation != 1f) {
            val sat = ColorMatrix().apply { setSaturation(params.saturation) }
            result.postConcat(sat)
        }

        val c = params.contrast
        val translate = (-0.5f * c + 0.5f) * 255f + (params.brightness * 180f)
        val bcMatrix = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, translate,
                0f, c, 0f, 0f, translate,
                0f, 0f, c, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        result.postConcat(bcMatrix)

        return result
    }

    fun applyPhotoEdits(source: Bitmap, params: PhotoEditParams): Bitmap {
        val transform = Matrix()
        if (params.rotationDegrees != 0) {
            transform.postRotate(params.rotationDegrees.toFloat())
        }
        if (params.flipHorizontal) {
            transform.postScale(-1f, 1f)
        }
        val transformed = if (!transform.isIdentity) {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, transform, true)
        } else {
            source
        }

        val cropped = applyAspectCrop(transformed, params.cropAspect)

        val output = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(buildColorMatrix(params))
        }
        canvas.drawBitmap(cropped, 0f, 0f, paint)
        return output
    }

    private fun applyAspectCrop(bitmap: Bitmap, aspect: CropAspect): Bitmap {
        val targetRatio = aspect.ratio ?: return bitmap
        val w = bitmap.width
        val h = bitmap.height
        val currentRatio = w.toFloat() / h.toFloat()
        return if (currentRatio > targetRatio) {
            val newW = (h * targetRatio).roundToInt().coerceIn(1, w)
            val startX = ((w - newW) / 2).coerceAtLeast(0)
            Bitmap.createBitmap(bitmap, startX, 0, newW, h)
        } else {
            val newH = (w / targetRatio).roundToInt().coerceIn(1, h)
            val startY = ((h - newH) / 2).coerceAtLeast(0)
            Bitmap.createBitmap(bitmap, 0, startY, w, newH)
        }
    }

    fun shareMediaItems(context: Context, items: List<GalleryItem>): Boolean {
        val uris = items.mapNotNull { item ->
            if (!item.contentUri.isNullOrBlank()) {
                Uri.parse(item.contentUri)
            } else {
                val file = if (item.isVideoItem()) {
                    getLocalVideoFile(context, item.localFileName)
                } else {
                    getLocalPhotoFile(context, item.localFileName)
                } ?: return@mapNotNull null
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
        }
        if (uris.isEmpty()) return false

        val hasVideos = items.any { it.isVideoItem() }
        val allVideos = items.all { it.isVideoItem() }
        val mime = when {
            allVideos -> "video/mp4"
            hasVideos -> "*/*"
            else -> "image/jpeg"
        }

        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uris.first())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        val chooser = Intent.createChooser(intent, "Share via…")
        context.startActivity(chooser)
        return true
    }

    suspend fun setItemAsWallpaper(
        context: Context,
        item: GalleryItem,
        target: WallpaperTarget
    ): Boolean = withContext(Dispatchers.IO) {
        if (item.isVideoItem()) return@withContext false
        val bitmap = try {
            if (!item.contentUri.isNullOrBlank()) {
                decodeSampledBitmapFromUri(context, Uri.parse(item.contentUri), maxEdge = 2560)
            } else {
                val file = getLocalPhotoFile(context, item.localFileName) ?: return@withContext false
                decodeSampledBitmapFromUri(context, Uri.fromFile(file), maxEdge = 2560)
            }
        } catch (_: Exception) {
            null
        } ?: return@withContext false

        return@withContext try {
            val wm = WallpaperManager.getInstance(context)
            val flags = when (target) {
                WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
                WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
                WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
            }
            wm.setBitmap(bitmap, null, true, flags)
            true
        } catch (_: Exception) {
            false
        } finally {
            bitmap.recycle()
        }
    }

    fun openSystemAppSettings(context: Context): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        } catch (_: Exception) {
            null
        }
    }

    private fun createFallbackVideoThumbnail(): Bitmap {
        val bmp = Bitmap.createBitmap(480, 480, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawColor(0xFF152334.toInt())
        return bmp
    }

    private fun decodeSampledBitmapFromUri(context: Context, uri: Uri, maxEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        while (longest / sampleSize > maxEdge * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val raw = context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOpts)
        } ?: return null

        return scaleDown(raw, maxEdge)
    }

    fun scaleDown(source: Bitmap, maxEdge: Int): Bitmap {
        val longest = maxOf(source.width, source.height)
        if (longest <= maxEdge) return source
        val scale = min(maxEdge.toFloat() / source.width, maxEdge.toFloat() / source.height)
        val newW = (source.width * scale).roundToInt().coerceAtLeast(1)
        val newH = (source.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, newW, newH, true)
    }
}
