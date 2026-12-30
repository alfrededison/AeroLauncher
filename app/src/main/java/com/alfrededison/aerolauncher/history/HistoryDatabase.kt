package com.alfrededison.aerolauncher.history

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import com.alfrededison.aerolauncher.badges.BadgeOwner
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "note", indices = [Index("notificationKey"), Index("time")])
data class NoteRow(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val notificationKey: String,
    val packageName: String,
    val user: Long,
    val time: Long,
    val title: String,
    val text: String,
    /** Còn nằm trên bảng thông báo của máy. */
    val showing: Boolean,
) {
    val owner get() = BadgeOwner(packageName, user)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM note WHERE time >= :since ORDER BY time DESC, id DESC")
    fun since(since: Long): Flow<List<NoteRow>>

    /** Lần báo gần nhất của [key] vẫn đang hiện và y hệt. Null khi chưa có lần nào. */
    @Query("SELECT showing AND title = :title AND text = :text FROM note WHERE notificationKey = :key ORDER BY id DESC LIMIT 1")
    suspend fun repeats(key: String, title: String, text: String): Boolean?

    @Insert
    suspend fun add(row: NoteRow)

    @Query("UPDATE note SET showing = 0 WHERE notificationKey = :key")
    suspend fun removed(key: String)

    @Query("UPDATE note SET showing = 0 WHERE notificationKey NOT IN (:keys)")
    suspend fun removedAllExcept(keys: List<String>)

    @Query("DELETE FROM note WHERE time < :time")
    suspend fun deleteBefore(time: Long)

    @Query("DELETE FROM note")
    suspend fun clear()
}

/** Tách khỏi `LauncherDatabase` để nội dung thông báo không đi theo bản sao lưu của Google. */
@Database(entities = [NoteRow::class], version = 1)
abstract class HistoryDatabase : RoomDatabase() {
    abstract fun dao(): HistoryDao
}
