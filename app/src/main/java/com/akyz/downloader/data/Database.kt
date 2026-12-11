package com.akyz.downloader.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

enum class DownloadStatus { QUEUED, RUNNING, COMPLETED, FAILED, CANCELLED }

@Entity(tableName = "downloads")
data class DownloadItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceUrl: String,
    val pageUrl: String,
    val title: String,
    val platform: String,
    val mediaType: String,
    val qualityLabel: String,
    val mimeType: String,
    val fileName: String,
    val thumbnailUrl: String?,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val bytes: Long = 0,
    val total: Long = -1,
    val error: String? = null,
    val localUri: String? = null,
    val filePath: String? = null,
    val hidden: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadItem>>

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun get(id: Long): DownloadItem?

    @Insert
    suspend fun insert(item: DownloadItem): Long

    // Las actualizaciones del worker nunca reviven una descarga cancelada.
    @Query("UPDATE downloads SET status = :status, error = :error WHERE id = :id AND status != 'CANCELLED'")
    suspend fun setStatus(id: Long, status: DownloadStatus, error: String? = null)

    @Query("UPDATE downloads SET bytes = :bytes, total = :total WHERE id = :id AND status != 'CANCELLED'")
    suspend fun setProgress(id: Long, bytes: Long, total: Long)

    @Query(
        "UPDATE downloads SET status = 'COMPLETED', error = NULL, localUri = :uri, filePath = :path, " +
            "bytes = :bytes, total = :bytes, mimeType = :mime WHERE id = :id AND status != 'CANCELLED'",
    )
    suspend fun complete(id: Long, uri: String, path: String?, bytes: Long, mime: String): Int

    @Query("UPDATE downloads SET status = 'CANCELLED', error = NULL WHERE id = :id AND status IN ('QUEUED','RUNNING')")
    suspend fun cancel(id: Long): Int

    @Query("UPDATE downloads SET status = 'QUEUED', error = NULL WHERE id = :id")
    suspend fun requeue(id: Long)

    @Query("UPDATE downloads SET title = :title, fileName = :fileName, filePath = :path, localUri = :uri WHERE id = :id")
    suspend fun rename(id: Long, title: String, fileName: String, path: String?, uri: String)

    @Query("UPDATE downloads SET hidden = 1 WHERE id = :id AND status = 'COMPLETED'")
    suspend fun hide(id: Long)

    @Query("UPDATE downloads SET hidden = 1 WHERE status = 'COMPLETED'")
    suspend fun hideCompleted()

    @Query("SELECT id FROM downloads WHERE status IN ('FAILED','CANCELLED')")
    suspend fun unsuccessfulIds(): List<Long>

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(entities = [DownloadItem::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun downloads(): DownloadDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "akyz.db").build()
    }
}
