package com.alfrededison.aerolauncher.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.layout.AppKey
import com.alfrededison.aerolauncher.perf.Session
import com.alfrededison.aerolauncher.perf.Stats

/** Một lần dùng app. Các điểm của biểu đồ nối bằng dấu phẩy, để trống chỗ không ghi được. */
@Entity(tableName = "session")
data class SessionRow(
    @PrimaryKey(autoGenerate = true) val id: Long,
    @Embedded val app: AppKey,
    val start: Long,
    val end: Long,
    @Embedded(prefix = "cpu_") val cpu: StatsRow?,
    @Embedded(prefix = "gpu_") val gpu: StatsRow?,
    val partial: Boolean,
    val cpuPoints: String,
    val gpuPoints: String,
)

data class StatsRow(val average: Int, val max: Int)

@Dao
abstract class SessionDao {
    @Query("SELECT * FROM session ORDER BY `end` DESC, id DESC")
    protected abstract suspend fun rows(): List<SessionRow>

    @Insert
    protected abstract suspend fun insert(rows: List<SessionRow>)

    @Query("DELETE FROM session WHERE `end` < :oldest")
    protected abstract suspend fun deleteBefore(oldest: Long)

    @Query("DELETE FROM session WHERE id NOT IN (SELECT id FROM session ORDER BY `end` DESC, id DESC LIMIT :count)")
    protected abstract suspend fun keepNewest(count: Int)

    /** Thêm [added], bỏ những lần quá cũ rồi trả về phần còn lại, mới nhất đứng đầu. */
    @Transaction
    open suspend fun update(added: List<Session>, now: Long): List<Session> {
        insert(added.map { it.toRow() })
        deleteBefore(now - Tokens.Performance.KEEP_SESSIONS_MS)
        keepNewest(Tokens.Performance.MAX_SESSIONS)
        return rows().map { it.toSession() }
    }
}

private fun Session.toRow() = SessionRow(
    0,
    app,
    from,
    to,
    cpu?.let { StatsRow(it.average, it.max) },
    gpu?.let { StatsRow(it.average, it.max) },
    partial,
    cpuPoints.joinToString(",") { it?.toString().orEmpty() },
    gpuPoints.joinToString(",") { it?.toString().orEmpty() },
)

private fun SessionRow.toSession() = Session(
    app,
    start,
    end,
    cpu?.let { Stats(it.average, it.max) },
    gpu?.let { Stats(it.average, it.max) },
    partial,
    cpuPoints.split(",").map(String::toIntOrNull),
    gpuPoints.split(",").map(String::toIntOrNull),
)

/** Nằm ở file riêng để không theo bản sao lưu của Google, xem `data_extraction_rules.xml`. */
@Database(entities = [SessionRow::class], version = 1)
abstract class SessionDatabase : RoomDatabase() {
    abstract fun dao(): SessionDao

    companion object {
        const val FILE = "history.db"
    }
}
