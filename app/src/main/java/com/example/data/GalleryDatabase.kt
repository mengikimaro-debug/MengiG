package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.model.GalleryItem
import com.example.model.LinkedFolder
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "media_items")
data class MediaItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val albumName: String,
    val localFileName: String,
    val thumbnailFileName: String,
    val mediaType: String,
    val durationMs: Long,
    val widthPx: Int,
    val heightPx: Int,
    val sizeBytes: Long = 0L,
    val favorite: Boolean,
    val filterApplied: String,
    val createdAtMs: Long
)

@Entity(tableName = "custom_albums")
data class AlbumEntity(
    @PrimaryKey val name: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "linked_folders")
data class LinkedFolderEntity(
    @PrimaryKey val treeUri: String,
    val displayName: String,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "favorite_keys")
data class FavoriteKeyEntity(
    @PrimaryKey val itemKey: String,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "trashed_items")
data class TrashedItemEntity(
    @PrimaryKey val itemKey: String,
    val trashedAtMs: Long = System.currentTimeMillis()
)

fun MediaItemEntity.toDomain(
    isFavoriteOverride: Boolean,
    trashedAtMs: Long? = null
): GalleryItem = GalleryItem(
    itemKey = "local_$id",
    localDbId = id,
    contentUri = null,
    title = title,
    albumName = albumName,
    localFileName = localFileName,
    thumbnailFileName = thumbnailFileName,
    mediaType = mediaType,
    durationMs = durationMs,
    widthPx = widthPx,
    heightPx = heightPx,
    sizeBytes = sizeBytes,
    favorite = favorite || isFavoriteOverride,
    filterApplied = filterApplied,
    createdAtMs = createdAtMs,
    trashedAtMs = trashedAtMs
)

fun LinkedFolderEntity.toDomain(): LinkedFolder = LinkedFolder(
    treeUri = treeUri,
    displayName = displayName,
    addedAtMs = addedAtMs
)

@Dao
interface MediaDao {
    @Query("SELECT * FROM media_items ORDER BY createdAtMs DESC")
    fun observeAllMedia(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM custom_albums ORDER BY createdAtMs DESC")
    fun observeCustomAlbums(): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM linked_folders ORDER BY addedAtMs DESC")
    fun observeLinkedFolders(): Flow<List<LinkedFolderEntity>>

    @Query("SELECT itemKey FROM favorite_keys")
    fun observeFavoriteKeys(): Flow<List<String>>

    @Query("SELECT * FROM trashed_items ORDER BY trashedAtMs DESC")
    fun observeTrashedItems(): Flow<List<TrashedItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMedia(item: MediaItemEntity): Long

    @Query("UPDATE media_items SET favorite = :favorite WHERE id = :id")
    suspend fun updateFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE media_items SET title = :title, albumName = :albumName WHERE id = :id")
    suspend fun updateTitleAndAlbum(id: Long, title: String, albumName: String)

    @Query("UPDATE media_items SET albumName = :albumName WHERE id = :id")
    suspend fun updateAlbum(id: Long, albumName: String)

    @Query(
        "UPDATE media_items SET localFileName = :localFileName, thumbnailFileName = :thumbnailFileName, " +
            "filterApplied = :filterApplied, widthPx = :widthPx, heightPx = :heightPx, sizeBytes = :sizeBytes WHERE id = :id"
    )
    suspend fun updateEditedFile(
        id: Long,
        localFileName: String,
        thumbnailFileName: String,
        filterApplied: String,
        widthPx: Int,
        heightPx: Int,
        sizeBytes: Long
    )

    @Query("DELETE FROM media_items WHERE id = :id")
    suspend fun deleteMediaById(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAlbum(album: AlbumEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLinkedFolder(folder: LinkedFolderEntity)

    @Query("DELETE FROM linked_folders WHERE treeUri = :treeUri")
    suspend fun deleteLinkedFolder(treeUri: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavoriteKey(fav: FavoriteKeyEntity)

    @Query("DELETE FROM favorite_keys WHERE itemKey = :itemKey")
    suspend fun deleteFavoriteKey(itemKey: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrashedItem(trashed: TrashedItemEntity)

    @Query("DELETE FROM trashed_items WHERE itemKey = :itemKey")
    suspend fun deleteTrashedItem(itemKey: String)

    @Query("DELETE FROM trashed_items")
    suspend fun clearAllTrashedItems()
}

@Database(
    entities = [
        MediaItemEntity::class,
        AlbumEntity::class,
        LinkedFolderEntity::class,
        FavoriteKeyEntity::class,
        TrashedItemEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class GalleryDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao

    companion object {
        @Volatile
        private var INSTANCE: GalleryDatabase? = null

        fun getInstance(context: Context): GalleryDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    GalleryDatabase::class.java,
                    "mengi_g_gallery.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
