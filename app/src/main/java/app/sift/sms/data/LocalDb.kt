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
    val isRecharge: Boolean get() = kind == "RECHARGE"
    val isDelivery: Boolean get() = kind == "DELIVERY"
    val isTrip: Boolean get() = kind == "TRAIN" || kind == "FLIGHT" || kind == "BUS"
    /** Added by hand from the + button (not from an SMS). */
    val isCustom: Boolean get() = kind == "CUSTOM"
    /** Autopay / e-mandate debit announced in advance. [route] = merchant, [number] = which bank(s). */
    val isAutopay: Boolean get() = kind == "AUTOPAY"
    /** Doctor / lab / service booking. [number] = token, [route] = department · place, [time] = "HH:mm". */
    val isAppointment: Boolean get() = kind == "APPOINTMENT"
    /** On-call rotation start (or end when [seat] == "end"). [route] = rotation names, [time] = "HH:mm" local. */
    val isOnCall: Boolean get() = kind == "ON_CALL"
}

/** A deleted SMS kept for [BIN_DAYS] days so it can be restored. [batch] groups one delete action (e.g. a whole chat). */
@Entity(tableName = "bin")
data class BinMessage(
    @PrimaryKey(autoGenerate = true) val binId: Long = 0,
    val origId: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val date: Long,
    val dateSent: Long,
    val type: Int,
    val read: Int,
    val subId: Int,
    val starred: Boolean,
    val deletedAt: Long,
    val batch: String,
    /** True when the whole conversation was deleted (shown as one item in the bin). */
    val wholeChat: Boolean,
)

const val BIN_DAYS = 30

/** An SMS the user scheduled to send later. */
@Entity(tableName = "scheduled_sms")
data class ScheduledSms(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val threadId: Long,
    val address: String,
    val body: String,
    val subId: Int,
    val sendAt: Long,
)

/**
 * What Sift learned about each inbox SMS, worked out once when it arrives (or on the first scan),
 * so screens don't re-run the classifier over months of messages. Stays on the phone.
 */
@Entity(tableName = "msg_index")
data class MsgIndex(
    @PrimaryKey val smsId: Long,
    val threadId: Long,
    val date: Long,
    val address: String,
    val category: String,
    val otp: String?,
    /** Body kept only for OTP messages (for the OTPs tab). */
    val otpBody: String?,
    /** Worth reading for Finance: transactions, bills, card statements/payments, mandates. */
    val fin: Boolean,
    val amount: Double?,
    val currency: String,
    val direction: String?,
)

/** Row of [MetaDao.indexThreadCategories]; not a table. */
data class ThreadCategory(val threadId: Long, val category: String)

@Dao
interface MetaDao {
    // ---- message index
    @Query("SELECT MAX(smsId) FROM msg_index") fun indexMaxId(): Long?
    @Query("SELECT smsId FROM msg_index") fun indexIds(): List<Long>
    @androidx.room.Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE) fun indexInsert(rows: List<MsgIndex>)
    @Query("DELETE FROM msg_index WHERE smsId IN (:ids)") fun indexDelete(ids: List<Long>)
    @Query("DELETE FROM msg_index") fun indexClear()
    @Query("SELECT * FROM msg_index WHERE otp IS NOT NULL AND date > :since ORDER BY date DESC LIMIT :limit")
    fun indexOtps(since: Long, limit: Int): List<MsgIndex>
    @Query("SELECT * FROM msg_index WHERE category = 'TRANSACTION' AND date >= :since AND amount IS NOT NULL")
    fun indexTxnsSince(since: Long): List<MsgIndex>
    @Query("SELECT smsId FROM msg_index WHERE fin = 1 AND date > :since")
    fun indexFinIds(since: Long): List<Long>
    /** Categories of the given chats' messages, newest first (for "majority of the last 5" tab sorting). */
    @Query("SELECT threadId, category FROM msg_index WHERE threadId IN (:threadIds) ORDER BY date DESC")
    fun indexThreadCategories(threadIds: List<Long>): List<ThreadCategory>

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

    @Query("SELECT * FROM reminder WHERE (done = 1 OR dueEpochDay < :fromDay) AND dueEpochDay >= :sinceDay ORDER BY dueEpochDay DESC LIMIT 300")
    fun recentPast(fromDay: Long, sinceDay: Long): Flow<List<Reminder>>

    @Query("SELECT * FROM reminder WHERE kind = 'AUTOPAY' AND dueEpochDay = :day AND amount = :amount LIMIT 1")
    suspend fun autopayOn(day: Long, amount: String): Reminder?

    @Query("SELECT * FROM reminder WHERE kind = 'AUTOPAY' AND done = 0 AND dueEpochDay BETWEEN :from AND :to")
    suspend fun openAutopays(from: Long, to: Long): List<Reminder>

    @Query("SELECT * FROM reminder WHERE done = 0")
    suspend fun openReminders(): List<Reminder>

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

    @Query("UPDATE reminder SET done = 1 WHERE kind = 'DELIVERY' AND done = 0 AND address = :address AND (:orderId IS NULL OR number IS NULL OR number = :orderId)")
    suspend fun closeDeliveries(address: String, orderId: String?)

    @Query("SELECT COUNT(*) FROM reminder WHERE kind = 'DELIVERY' AND number = :orderId AND done = 0")
    suspend fun countOrder(orderId: String): Int

    @Query("UPDATE reminder SET smsId = :newId, threadId = :threadId WHERE smsId = :oldId")
    suspend fun moveReminder(oldId: Long, newId: Long, threadId: Long)

    // ---- bin

    @Insert
    suspend fun binInsert(items: List<BinMessage>)

    @Query("SELECT * FROM bin ORDER BY deletedAt DESC, date DESC")
    fun bin(): Flow<List<BinMessage>>

    @Query("SELECT * FROM bin WHERE batch IN (:batches) ORDER BY date ASC")
    suspend fun binBatches(batches: List<String>): List<BinMessage>

    @Query("DELETE FROM bin WHERE batch IN (:batches)")
    suspend fun binDeleteBatches(batches: List<String>)

    @Query("DELETE FROM bin")
    suspend fun binEmpty()

    @Query("DELETE FROM bin WHERE deletedAt < :before")
    suspend fun binPurge(before: Long): Int

    // ---- scheduled SMS

    @Insert
    suspend fun schedule(s: ScheduledSms): Long

    @Query("SELECT * FROM scheduled_sms WHERE id = :id")
    suspend fun scheduled(id: Long): ScheduledSms?

    @Query("SELECT * FROM scheduled_sms ORDER BY sendAt ASC")
    suspend fun allScheduled(): List<ScheduledSms>

    @Query("SELECT * FROM scheduled_sms WHERE threadId = :threadId ORDER BY sendAt ASC")
    fun scheduledFor(threadId: Long): Flow<List<ScheduledSms>>

    @Query("SELECT * FROM scheduled_sms ORDER BY sendAt ASC")
    fun scheduledAll(): Flow<List<ScheduledSms>>

    @Query("DELETE FROM scheduled_sms WHERE id = :id")
    suspend fun unschedule(id: Long)
}

@Database(
    entities = [BlockedSender::class, BlockedKeyword::class, StarredMessage::class, ThreadOverride::class, Reminder::class, BinMessage::class, ScheduledSms::class, MsgIndex::class],
    version = 5,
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

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `bin` (`binId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `origId` INTEGER NOT NULL, " +
                        "`threadId` INTEGER NOT NULL, `address` TEXT NOT NULL, `body` TEXT NOT NULL, `date` INTEGER NOT NULL, " +
                        "`dateSent` INTEGER NOT NULL, `type` INTEGER NOT NULL, `read` INTEGER NOT NULL, `subId` INTEGER NOT NULL, " +
                        "`starred` INTEGER NOT NULL, `deletedAt` INTEGER NOT NULL, `batch` TEXT NOT NULL, `wholeChat` INTEGER NOT NULL)",
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `scheduled_sms` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `threadId` INTEGER NOT NULL, " +
                        "`address` TEXT NOT NULL, `body` TEXT NOT NULL, `subId` INTEGER NOT NULL, `sendAt` INTEGER NOT NULL)",
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `msg_index` (`smsId` INTEGER NOT NULL, `threadId` INTEGER NOT NULL, `date` INTEGER NOT NULL, " +
                        "`address` TEXT NOT NULL, `category` TEXT NOT NULL, `otp` TEXT, `otpBody` TEXT, `fin` INTEGER NOT NULL, " +
                        "`amount` REAL, `currency` TEXT NOT NULL, `direction` TEXT, PRIMARY KEY(`smsId`))",
                )
            }
        }

        fun create(context: Context): LocalDb =
            Room.databaseBuilder(context, LocalDb::class.java, "sift-meta.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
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
