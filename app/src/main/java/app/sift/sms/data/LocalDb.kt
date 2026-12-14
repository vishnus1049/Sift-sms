package app.sift.sms.data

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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * App-private metadata layered on top of the system SMS provider.
 * Messages themselves always live in the Android SMS provider so other
 * apps and backups keep working; we only store user choices here.
 */

@Entity(tableName = "blocked_sender")
data class BlockedSender(@PrimaryKey val address: String, val addedAt: Long = System.currentTimeMillis())

@Entity(tableName = "blocked_keyword")
data class BlockedKeyword(@PrimaryKey val keyword: String)

@Entity(tableName = "starred")
data class StarredMessage(
    @PrimaryKey val smsId: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val date: Long,
)

/** Per-thread user override: manual tab move, archive, pin. */
@Entity(tableName = "thread_override")
data class ThreadOverride(
    @PrimaryKey val threadId: Long,
    val tab: String? = null,
    val archived: Boolean = false,
    val pinned: Boolean = false,
)

/** Upcoming bill due date or trip, extracted from an SMS. */
@Entity(tableName = "reminder")
data class Reminder(
    @PrimaryKey val smsId: Long,
    val threadId: Long,
    val address: String,
    /** "BILL" or "TRAIN" / "FLIGHT" / "BUS". */
    val kind: String,
    val title: String,
    val amount: String?,
    val minDue: String?,
    /** LocalDate.toEpochDay() of the due date / journey date. */
    val dueEpochDay: Long?,
    val pnr: String?,
    val number: String?,
    val time: String?,
    val route: String?,
    val seat: String?,
    val receivedAt: Long,
    val done: Boolean,
) {
    val isBill: Boolean get() = kind == "BILL"
}

@Dao
interface MetaDao {
    @Query("SELECT * FROM blocked_sender ORDER BY addedAt DESC")
    fun blockedSenders(): Flow<List<BlockedSender>>

    @Query("SELECT address FROM blocked_sender")
    suspend fun blockedAddresses(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun block(sender: BlockedSender)

    @Query("DELETE FROM blocked_sender WHERE address = :address")
    suspend fun unblock(address: String)

    @Query("SELECT * FROM blocked_keyword")
    fun blockedKeywords(): Flow<List<BlockedKeyword>>

    @Query("SELECT keyword FROM blocked_keyword")
    suspend fun blockedKeywordList(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addKeyword(k: BlockedKeyword)

    @Query("DELETE FROM blocked_keyword WHERE keyword = :keyword")
    suspend fun removeKeyword(keyword: String)

    @Query("SELECT * FROM starred ORDER BY date DESC")
    fun starred(): Flow<List<StarredMessage>>

    @Query("SELECT smsId FROM starred")
    fun starredIds(): Flow<List<Long>>

    @Query("SELECT smsId FROM starred")
    suspend fun starredIdsOnce(): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun star(m: StarredMessage)

    @Query("DELETE FROM starred WHERE smsId = :smsId")
    suspend fun unstar(smsId: Long)

    @Query("SELECT * FROM thread_override")
    suspend fun overrides(): List<ThreadOverride>

    @Query("SELECT * FROM thread_override WHERE threadId = :threadId")
    suspend fun override(threadId: Long): ThreadOverride?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setOverride(o: ThreadOverride)

    // ---- reminders

    @Query("SELECT * FROM reminder WHERE done = 0 AND dueEpochDay >= :fromDay ORDER BY dueEpochDay ASC, time ASC")
    fun upcoming(fromDay: Long): Flow<List<Reminder>>

    @Query("SELECT * FROM reminder WHERE (done = 1 OR dueEpochDay < :fromDay) AND dueEpochDay >= :sinceDay ORDER BY dueEpochDay DESC LIMIT 50")
    fun recentPast(fromDay: Long, sinceDay: Long): Flow<List<Reminder>>

    @Query("SELECT * FROM reminder WHERE smsId = :smsId")
    suspend fun reminder(smsId: Long): Reminder?

    @Query("SELECT COUNT(*) FROM reminder WHERE kind = :kind AND address = :address AND dueEpochDay = :day")
    suspend fun countSame(kind: String, address: String, day: Long): Int

    @Query("SELECT COUNT(*) FROM reminder WHERE pnr = :pnr AND dueEpochDay = :day")
    suspend fun countPnr(pnr: String, day: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReminder(r: Reminder): Long

    @Query("UPDATE reminder SET done = :done WHERE smsId = :smsId")
    suspend fun setDone(smsId: Long, done: Boolean)

    @Query("DELETE FROM reminder WHERE smsId = :smsId")
    suspend fun deleteReminder(smsId: Long)
}

@Database(
    entities = [BlockedSender::class, BlockedKeyword::class, StarredMessage::class, ThreadOverride::class, Reminder::class],
    version = 2,
    exportSchema = false,
)
abstract class LocalDb : RoomDatabase() {
    abstract fun meta(): MetaDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reminder` (`smsId` INTEGER NOT NULL, `threadId` INTEGER NOT NULL, " +
                        "`address` TEXT NOT NULL, `kind` TEXT NOT NULL, `title` TEXT NOT NULL, `amount` TEXT, `minDue` TEXT, " +
                        "`dueEpochDay` INTEGER, `pnr` TEXT, `number` TEXT, `time` TEXT, `route` TEXT, `seat` TEXT, " +
                        "`receivedAt` INTEGER NOT NULL, `done` INTEGER NOT NULL, PRIMARY KEY(`smsId`))",
                )
            }
        }

        fun create(context: Context): LocalDb =
            Room.databaseBuilder(context, LocalDb::class.java, "sift-meta.db").addMigrations(MIGRATION_1_2).build()
    }
}

/** Normalises numbers so "+91 98470 12345" and "9847012345" match. Headers keep their core, e.g. "HDFCBK". */
fun normalizeAddress(address: String): String {
    val a = address.trim()
    val digits = a.filter { it.isDigit() }
    if (a.none { it.isLetter() } && digits.length >= 10) return digits.takeLast(10)
    val parts = a.uppercase().split("-")
    return if (parts.size >= 2 && parts[0].length == 2) parts[1] else a.uppercase()
}
