package com.example.model

enum class GalleryViewMode {
    GRID,
    LIST
}

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class MediaFilterType(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    VIDEOS("Videos")
}

enum class PhotoFilter(val displayName: String) {
    ORIGINAL("Original"),
    VIVID("Vivid"),
    GOLDEN("Golden"),
    SUNSET("Sunset"),
    COOL("Cool"),
    EMERALD("Emerald"),
    VINTAGE("Vintage"),
    SEPIA("Sepia"),
    CINEMA("Cinema"),
    NOIR("Noir"),
    FADE("Fade")
}

enum class CropAspect(val label: String, val ratio: Float?) {
    ORIGINAL("Original", null),
    SQUARE("1:1", 1f),
    FOUR_THREE("4:3", 4f / 3f),
    SIXTEEN_NINE("16:9", 16f / 9f)
}

data class PhotoEditParams(
    val filter: PhotoFilter = PhotoFilter.ORIGINAL,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val cropAspect: CropAspect = CropAspect.ORIGINAL
)

data class GalleryItem(
    val itemKey: String = "",
    val localDbId: Long? = null,
    val contentUri: String? = null,
    val title: String = "",
    val albumName: String = "Camera",
    val localFileName: String = "",
    val thumbnailFileName: String = "",
    val mediaType: String = "image",
    val durationMs: Long = 0L,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val sizeBytes: Long = 0L,
    val favorite: Boolean = false,
    val filterApplied: String = PhotoFilter.ORIGINAL.displayName,
    val createdAtMs: Long = System.currentTimeMillis(),
    val trashedAtMs: Long? = null
) {
    fun isVideoItem(): Boolean = mediaType.equals("video", ignoreCase = true)
    fun isFromDeviceStorage(): Boolean = !contentUri.isNullOrBlank()
    fun isTrashed(): Boolean = trashedAtMs != null
}

data class LinkedFolder(
    val treeUri: String,
    val displayName: String,
    val addedAtMs: Long
)

data class AlbumSummary(
    val name: String,
    val itemCount: Int,
    val coverItem: GalleryItem?
)

data class DeviceStorageStats(
    val totalBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val freeBytes: Long = 0L
) {
    val usedFraction: Float
        get() = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}
