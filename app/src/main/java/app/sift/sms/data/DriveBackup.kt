package app.sift.sms.data

import android.content.Context
import android.net.Uri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Google Drive backup. Uses the hidden per-app "appDataFolder" (scope drive.appdata):
 * Sift can only see its own backup file, never the rest of the user's Drive.
 */
object DriveBackup {
    private const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    private const val FILE_NAME = "sift-backup.xml.gz"
    private const val API = "https://www.googleapis.com/drive/v3"
    private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,size,modifiedTime"
    private const val WORK = "drive-backup"

    data class State(
        val connected: Boolean = false,
        val email: String? = null,
        val lastBackup: Long = 0,
        val lastSize: Long = 0,
        val frequency: String = "WEEKLY",
        val wifiOnly: Boolean = true,
        val lastError: String? = null,
    )

    val FREQUENCIES = linkedMapOf("OFF" to "Off", "DAILY" to "Daily", "WEEKLY" to "Weekly", "MONTHLY" to "Monthly")

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> get() = _state.asStateFlow()

    private fun sp(ctx: Context) = ctx.getSharedPreferences("sift_drive", Context.MODE_PRIVATE)

    fun load(ctx: Context): State {
        val s = sp(ctx)
        _state.value = State(
            connected = s.getBoolean("connected", false),
            email = s.getString("email", null),
            lastBackup = s.getLong("lastBackup", 0),
            lastSize = s.getLong("lastSize", 0),
            frequency = s.getString("frequency", "WEEKLY") ?: "WEEKLY",
            wifiOnly = s.getBoolean("wifiOnly", true),
            lastError = s.getString("lastError", null),
        )
        return _state.value
    }

    fun update(ctx: Context, block: (State) -> State) {
        val n = block(load(ctx))
        sp(ctx).edit()
            .putBoolean("connected", n.connected)
            .putString("email", n.email)
            .putLong("lastBackup", n.lastBackup)
            .putLong("lastSize", n.lastSize)
            .putString("frequency", n.frequency)
            .putBoolean("wifiOnly", n.wifiOnly)
            .putString("lastError", n.lastError)
            .apply()
        _state.value = n
    }

    // ---------------------------------------------------------------- authorization

    fun request(): AuthorizationRequest = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build()

    /** Starts authorization; the result either has a token or a PendingIntent the UI must launch. */
    suspend fun authorize(ctx: Context): AuthorizationResult = withContext(Dispatchers.IO) {
        Tasks.await(Identity.getAuthorizationClient(ctx).authorize(request()), 60, TimeUnit.SECONDS)
    }

    /** A token without any UI, or null if the user has to approve again. */
    suspend fun silentToken(ctx: Context): String? = runCatching { authorize(ctx).takeIf { !it.hasResolution() }?.accessToken }.getOrNull()

    suspend fun disconnect(ctx: Context) = withContext(Dispatchers.IO) {
        silentToken(ctx)?.let { t ->
            runCatching {
                val c = URL("https://oauth2.googleapis.com/revoke?token=" + URLEncoder.encode(t, "UTF-8")).openConnection() as HttpURLConnection
                c.requestMethod = "POST"; c.doOutput = true; c.outputStream.close(); c.responseCode; c.disconnect()
            }
        }
        update(ctx) { State(frequency = it.frequency, wifiOnly = it.wifiOnly) }
        schedule(ctx)
    }

    // ---------------------------------------------------------------- Drive REST

    data class Remote(val id: String, val size: Long, val modified: Long)

    private fun open(url: String, token: String, method: String = "GET"): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 60_000
            setRequestProperty("Authorization", "Bearer $token")
        }

    private fun HttpURLConnection.check(): HttpURLConnection {
        val code = responseCode
        if (code !in 200..299) {
            val msg = runCatching { errorStream?.bufferedReader()?.readText() }.getOrNull().orEmpty()
            val reason = runCatching { JSONObject(msg).getJSONObject("error").getString("message") }.getOrNull()
            disconnect()
            throw IOException("Google Drive error $code" + (reason?.let { ": $it" } ?: ""))
        }
        return this
    }

    private fun json(c: HttpURLConnection) = JSONObject(c.check().inputStream.bufferedReader().use { it.readText() }).also { c.disconnect() }

    private val rfc3339 = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    private fun parseTime(s: String?) = s?.let { runCatching { rfc3339.parse(it.take(19))?.time }.getOrNull() } ?: 0L

    suspend fun email(token: String): String? = withContext(Dispatchers.IO) {
        runCatching { json(open("$API/about?fields=user(emailAddress)", token)).getJSONObject("user").getString("emailAddress") }.getOrNull()
    }

    /** All Sift backups in the app folder, newest first. */
    suspend fun list(token: String): List<Remote> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode("name='$FILE_NAME' and trashed=false", "UTF-8")
        val files = json(open("$API/files?spaces=appDataFolder&q=$q&orderBy=modifiedTime%20desc&fields=files(id,size,modifiedTime)", token)).getJSONArray("files")
        (0 until files.length()).map { i ->
            val f = files.getJSONObject(i)
            Remote(f.getString("id"), f.optString("size", "0").toLongOrNull() ?: 0, parseTime(f.optString("modifiedTime")))
        }
    }

    /** Exports all messages, gzips them and uploads; older backups are removed only after the new one is safe. */
    suspend fun backup(ctx: Context, token: String, onProgress: (Backup.Progress) -> Unit): Pair<Backup.Result, Remote> = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "drive").apply { mkdirs() }
        val xml = File(dir, "backup.xml")
        val gz = File(dir, FILE_NAME)
        try {
            val result = Backup(ctx).export(Uri.fromFile(xml), onProgress)
            GZIPOutputStream(gz.outputStream().buffered()).use { out -> xml.inputStream().use { it.copyTo(out) } }
            xml.delete()

            val old = runCatching { list(token) }.getOrDefault(emptyList())
            val boundary = "sift-" + UUID.randomUUID()
            val c = open(UPLOAD, token, "POST").apply {
                doOutput = true
                setChunkedStreamingMode(64 * 1024)
                setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            }
            c.outputStream.buffered().use { os ->
                val meta = JSONObject().put("name", FILE_NAME).put("parents", org.json.JSONArray().put("appDataFolder"))
                os.write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n--$boundary\r\nContent-Type: application/gzip\r\n\r\n".toByteArray())
                gz.inputStream().use { it.copyTo(os) }
                os.write("\r\n--$boundary--\r\n".toByteArray())
            }
            val f = json(c)
            val remote = Remote(f.getString("id"), f.optString("size", "0").toLongOrNull() ?: gz.length(), parseTime(f.optString("modifiedTime")).takeIf { it > 0 } ?: System.currentTimeMillis())
            old.filter { it.id != remote.id }.forEach { o -> runCatching { open("$API/files/${o.id}", token, "DELETE").check().disconnect() } }
            result to remote
        } finally {
            xml.delete(); gz.delete()
        }
    }

    /** Downloads the newest backup and imports it (duplicates are skipped by [Backup.import]). */
    suspend fun restore(ctx: Context, token: String, onProgress: (Backup.Progress) -> Unit): Backup.Result = withContext(Dispatchers.IO) {
        val remote = list(token).firstOrNull() ?: throw IOException("No Sift backup found in this Google account")
        val dir = File(ctx.cacheDir, "drive").apply { mkdirs() }
        val xml = File(dir, "restore.xml")
        try {
            val c = open("$API/files/${remote.id}?alt=media", token).check()
            GZIPInputStream(c.inputStream.buffered()).use { input -> xml.outputStream().use { input.copyTo(it) } }
            c.disconnect()
            Backup(ctx).import(Uri.fromFile(xml), onProgress)
        } finally {
            xml.delete()
        }
    }

    // ---------------------------------------------------------------- auto backup

    fun schedule(ctx: Context) {
        val s = load(ctx)
        val wm = WorkManager.getInstance(ctx)
        val days = when (s.frequency) { "DAILY" -> 1L; "WEEKLY" -> 7L; "MONTHLY" -> 30L; else -> 0L }
        if (!s.connected || days == 0L) { wm.cancelUniqueWork(WORK); return }
        val req = PeriodicWorkRequestBuilder<DriveBackupWorker>(days, TimeUnit.DAYS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(if (s.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true)
                    .build(),
            )
            .setInitialDelay(days, TimeUnit.DAYS)
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, req)
    }
}

class DriveBackupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (!DriveBackup.load(ctx).connected) return Result.success()
        val token = DriveBackup.silentToken(ctx)
        if (token == null) {
            DriveBackup.update(ctx) { it.copy(lastError = "Auto backup needs you to reconnect Google Drive") }
            return Result.failure()
        }
        return runCatching { DriveBackup.backup(ctx, token) {} }.fold(
            onSuccess = { (_, remote) ->
                DriveBackup.update(ctx) { it.copy(lastBackup = remote.modified, lastSize = remote.size, lastError = null) }
                Result.success()
            },
            onFailure = { e ->
                DriveBackup.update(ctx) { it.copy(lastError = "Auto backup failed: ${e.message}") }
                if (runAttemptCount < 3) Result.retry() else Result.failure()
            },
        )
    }
}
