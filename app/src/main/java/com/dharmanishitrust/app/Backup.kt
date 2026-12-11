package com.dharmanishitrust.app

import android.accounts.Account
import android.accounts.AccountManager
import android.app.Activity
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.auth.GoogleAuthException
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

// ───────────────────────────── Encryption of the backup file ─────────────────────────────

/**
 * Backups are encrypted with a key derived from a random recovery code that is shown to the
 * administrator once. Without that code the file on Google Drive is unreadable (even to Google).
 */
internal object BackupCrypto {
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // no 0/O/1/I
    private val MAGIC = byteArrayOf(0x44, 0x4E, 0x42, 0x31) // "DNB1"
    private const val SALT = 16
    private const val IV = 12
    private const val ITERATIONS = 150_000

    /** 20 characters = 100 bits, shown as XXXX-XXXX-XXXX-XXXX-XXXX. */
    fun newCode(): String {
        val rnd = SecureRandom()
        val raw = CharArray(20) { ALPHABET[rnd.nextInt(ALPHABET.length)] }
        return String(raw).chunked(4).joinToString("-")
    }

    fun normalize(input: String): String = input.uppercase(Locale.ROOT).filter { it in ALPHABET }

    fun isWellFormed(input: String): Boolean = normalize(input).length == 20

    private fun key(code: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(normalize(code).toCharArray(), salt, ITERATIONS, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    fun encrypt(code: String, plain: ByteArray): ByteArray {
        val rnd = SecureRandom()
        val salt = ByteArray(SALT).also(rnd::nextBytes)
        val iv = ByteArray(IV).also(rnd::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(code, salt), GCMParameterSpec(128, iv))
        return MAGIC + salt + iv + cipher.doFinal(plain)
    }

    /** Returns null when the code is wrong or the file is damaged. */
    fun decrypt(code: String, blob: ByteArray): ByteArray? {
        if (blob.size < MAGIC.size + SALT + IV + 16) return null
        if (!blob.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) return null
        return try {
            val salt = blob.copyOfRange(MAGIC.size, MAGIC.size + SALT)
            val iv = blob.copyOfRange(MAGIC.size + SALT, MAGIC.size + SALT + IV)
            val body = blob.copyOfRange(MAGIC.size + SALT + IV, blob.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(code, salt), GCMParameterSpec(128, iv))
            cipher.doFinal(body)
        } catch (_: Exception) {
            null
        }
    }
}

// ───────────────────────────── Backup settings on this phone ─────────────────────────────

internal object BackupState {
    private const val PREFS = "backup_state"

    private fun p(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(c: Context) = p(c).getBoolean("enabled", false)
    fun email(c: Context): String = p(c).getString("email", "") ?: ""
    fun useLegacyAuth(c: Context): Boolean = p(c).getBoolean("legacy_auth", false)
    fun setLegacyAuth(c: Context, value: Boolean) {
        p(c).edit().putBoolean("legacy_auth", value).commit()
    }
    fun lastOkMs(c: Context) = p(c).getLong("last_ok", 0L)
    fun lastMessage(c: Context): String = p(c).getString("last_msg", "") ?: ""
    fun lastHash(c: Context): String = p(c).getString("last_hash", "") ?: ""

    fun code(c: Context): String? = p(c).getString("wrapped_code", null)?.let {
        runCatching { String(PinVault.unwrap(Base64.decode(it, Base64.NO_WRAP)), Charsets.UTF_8) }.getOrNull()
    }

    fun saveCode(c: Context, code: String) {
        val wrapped = Base64.encodeToString(PinVault.wrap(code.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        p(c).edit().putString("wrapped_code", wrapped).commit()
    }

    fun installId(c: Context): String {
        p(c).getString("install_id", null)?.let { return it }
        val id = ByteArray(4).also { SecureRandom().nextBytes(it) }
            .joinToString("") { "%02x".format(it) }
        p(c).edit().putString("install_id", id).commit()
        return id
    }

    fun enable(c: Context, email: String) {
        p(c).edit().putBoolean("enabled", true).putString("email", email).commit()
    }

    fun disable(c: Context) {
        p(c).edit().putBoolean("enabled", false).commit()
    }

    fun record(c: Context, ok: Boolean, message: String, hash: String? = null) {
        val e = p(c).edit().putString("last_msg", message)
        if (ok) e.putLong("last_ok", System.currentTimeMillis())
        if (hash != null) e.putString("last_hash", hash)
        e.commit()
    }

    fun clear(c: Context) {
        p(c).edit().clear().commit()
    }

    fun summary(c: Context): String {
        val ok = lastOkMs(c)
        val msg = lastMessage(c)
        val whenText = if (ok == 0L) "No backup yet" else
            "Last backup check: " + DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.getDefault())
                .format(Instant.ofEpochMilli(ok).atZone(ZoneId.systemDefault()))
        return if (msg.isBlank()) whenText else "$whenText\n$msg"
    }
}

// ───────────────────────────── Google authorisation ─────────────────────────────

internal sealed interface DriveAuth {
    data class Ready(val token: String, val emailHint: String = "") : DriveAuth
    data class NeedsConsent(val intent: PendingIntent) : DriveAuth
    data class NeedsAccountPicker(val intent: Intent) : DriveAuth
    data class NeedsConsentIntent(val intent: Intent, val email: String) : DriveAuth
    data class Failed(val message: String) : DriveAuth
}

/** Asks Google Play services for permission to use only this app's hidden Drive folder. */
internal object DriveAccess {
    private const val SCOPE_URI = "https://www.googleapis.com/auth/drive.appdata"
    private val SCOPE = Scope(SCOPE_URI)
    private const val OAUTH_SCOPE = "oauth2:$SCOPE_URI"

    /** Blocking: call off the main thread. */
    fun authorize(context: Context): DriveAuth {
        val savedEmail = BackupState.email(context)
        if (BackupState.useLegacyAuth(context) && savedEmail.isNotBlank()) {
            return authorizeLegacyAccount(context, savedEmail)
        }
        return try {
            val request = AuthorizationRequest.builder().setRequestedScopes(listOf(SCOPE)).build()
            val result = Tasks.await(
                Identity.getAuthorizationClient(context).authorize(request), 60, TimeUnit.SECONDS
            )
            toAuth(result)
        } catch (e: Exception) {
            val api = (e as? ApiException) ?: (e.cause as? ApiException)
            if (api?.statusCode == 8) {
                if (savedEmail.isNotBlank()) authorizeLegacyAccount(context, savedEmail)
                else legacyAccountPickerIntent()
            } else {
                DriveAuth.Failed(describe(e))
            }
        }
    }

    /**
     * Turns the result of Google's permission screen into a DriveAuth. A non-OK result is not always a
     * cancel: Google can attach the real error (for example code 10 = OAuth client / SHA-1 problem), so
     * the attached data is read before falling back to "cancelled". If GMS fails internally with code 8
     * (seen on older Play Services / sideloaded builds), falls back to GoogleAuthUtil + AccountManager.
     */
    fun fromResult(context: Context, resultCode: Int, data: Intent?): DriveAuth {
        if (resultCode == Activity.RESULT_OK) return fromIntentOrFallback(context, data)
        if (data != null) {
            val auth = fromIntentOrFallback(context, data)
            if (auth !is DriveAuth.Failed || !auth.message.endsWith("cancelled.")) return auth
        }
        return DriveAuth.Failed("Google sign-in was cancelled (result code $resultCode).")
    }

    private fun fromIntentOrFallback(context: Context, data: Intent?): DriveAuth = try {
        toAuth(Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data))
    } catch (e: Exception) {
        val api = (e as? ApiException) ?: (e.cause as? ApiException)
        if (api?.statusCode == 8) {
            val savedEmail = BackupState.email(context)
            if (savedEmail.isNotBlank()) authorizeLegacyAccount(context, savedEmail)
            else legacyAccountPickerIntent()
        } else {
            DriveAuth.Failed(describe(e))
        }
    }

    fun legacyAccountPickerIntent(): DriveAuth = DriveAuth.NeedsAccountPicker(
        AccountManager.newChooseAccountIntent(
            null,
            null,
            arrayOf(GoogleAuthUtil.GOOGLE_ACCOUNT_TYPE),
            null,
            null,
            null,
            null
        )
    )

    /** Blocking: call off the main thread. */
    fun authorizeLegacyAccount(context: Context, email: String): DriveAuth = try {
        val token = GoogleAuthUtil.getToken(
            context.applicationContext,
            Account(email, GoogleAuthUtil.GOOGLE_ACCOUNT_TYPE),
            OAUTH_SCOPE
        )
        BackupState.setLegacyAuth(context, true)
        DriveAuth.Ready(token, email)
    } catch (e: UserRecoverableAuthException) {
        val intent = e.intent
        if (intent != null) DriveAuth.NeedsConsentIntent(intent, email)
        else DriveAuth.Failed("Google needs permission to access Drive, but no consent screen was returned.")
    } catch (e: GoogleAuthException) {
        DriveAuth.Failed(describeLegacy(e))
    } catch (_: IOException) {
        DriveAuth.Failed("No internet connection.")
    } catch (e: Exception) {
        DriveAuth.Failed("Google sign-in failed: ${e.message ?: e.javaClass.simpleName}")
    }

    fun clearToken(context: Context, token: String) {
        runCatching { GoogleAuthUtil.clearToken(context.applicationContext, token) }
    }

    private fun toAuth(r: AuthorizationResult): DriveAuth {
        if (r.hasResolution()) {
            val pending = r.pendingIntent
            return if (pending != null) DriveAuth.NeedsConsent(pending)
            else DriveAuth.Failed("Google could not show the permission screen.")
        }
        val token = r.accessToken
        return if (token != null) DriveAuth.Ready(token)
        else DriveAuth.Failed("Google did not give access to Drive.")
    }

    private fun describeLegacy(e: GoogleAuthException): String {
        val msg = e.message.orEmpty()
        return if (msg.contains("UNREGISTERED", ignoreCase = true) ||
            msg.contains("Unknown", ignoreCase = true)
        ) {
            "Google sign-in could not verify this app (${msg.ifBlank { "OAuth/SHA-1 error" }}). " +
                "Check that Google Drive API is enabled and this build's SHA-1 is added in Google Cloud Console."
        } else {
            "Google sign-in failed: ${msg.ifBlank { e.javaClass.simpleName }}"
        }
    }

    private fun describe(e: Throwable): String {
        val api = (e as? ApiException) ?: (e.cause as? ApiException)
        return when (api?.statusCode) {
            10 -> "Google sign-in is not set up for this app yet (OAuth client or SHA-1 fingerprint missing in Google Cloud)."
            7 -> "No internet connection."
            16, 12501 -> "Google sign-in was cancelled."
            null -> if (e is IOException || e.cause is IOException) "No internet connection."
            else "Google sign-in failed: ${e.message ?: e.javaClass.simpleName}"
            else -> "Google sign-in failed (code ${api.statusCode})."
        }
    }
}

// ───────────────────────────── Google Drive (hidden app folder) ─────────────────────────────

internal class DriveException(val code: Int, message: String) : IOException(message)

internal class DriveApi(private val token: String) {
    class Remote(val id: String, val name: String)

    private fun open(url: String, method: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 60_000
            setRequestProperty("Authorization", "Bearer $token")
        }

    private fun finish(conn: HttpURLConnection): ByteArray {
        try {
            val code = conn.responseCode
            if (code in 200..299) return conn.inputStream.use { it.readBytes() }
            val detail = conn.errorStream?.use { it.readBytes().decodeToString() }.orEmpty()
            val hint = when (code) {
                401, 403 -> "Google refused access. Check the Drive API and OAuth setup. "
                else -> ""
            }
            throw DriveException(code, "${hint}Google Drive error $code ${detail.take(160)}".trim())
        } finally {
            conn.disconnect()
        }
    }

    /** Also proves Drive access works; returns the signed-in Google address. */
    fun aboutEmail(): String {
        val body = finish(open("https://www.googleapis.com/drive/v3/about?fields=user", "GET"))
        return JSONObject(body.decodeToString()).optJSONObject("user")?.optString("emailAddress").orEmpty()
    }

    /** Newest first. */
    fun list(): List<Remote> {
        val q = URLEncoder.encode("name contains 'dnt-backup-'", "UTF-8")
        val fields = URLEncoder.encode("files(id,name,createdTime)", "UTF-8")
        val url = "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&pageSize=1000" +
            "&orderBy=createdTime%20desc&fields=$fields&q=$q"
        val files = JSONObject(finish(open(url, "GET")).decodeToString()).optJSONArray("files") ?: JSONArray()
        return (0 until files.length()).map {
            val o = files.getJSONObject(it)
            Remote(o.getString("id"), o.getString("name"))
        }
    }

    fun upload(name: String, bytes: ByteArray) {
        val boundary = "dnt" + System.nanoTime()
        val meta = JSONObject().put("name", name).put("parents", JSONArray().put("appDataFolder")).toString()
        val out = ByteArrayOutputStream()
        out.write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n".toByteArray())
        out.write("--$boundary\r\nContent-Type: application/octet-stream\r\n\r\n".toByteArray())
        out.write(bytes)
        out.write("\r\n--$boundary--".toByteArray())
        val body = out.toByteArray()
        val conn = open("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id", "POST")
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
        conn.setFixedLengthStreamingMode(body.size)
        conn.outputStream.use { it.write(body) }
        finish(conn)
    }

    fun download(id: String): ByteArray =
        finish(open("https://www.googleapis.com/drive/v3/files/$id?alt=media", "GET"))

    fun delete(id: String) {
        finish(open("https://www.googleapis.com/drive/v3/files/$id", "DELETE"))
    }
}

// ───────────────────────────── Backup / restore logic ─────────────────────────────

internal sealed interface BackupResult {
    data class Uploaded(val records: Int) : BackupResult
    data class Skipped(val reason: String) : BackupResult
}

internal sealed interface RestoreResult {
    data class Restored(val records: Int) : RestoreResult
    data object NotEmpty : RestoreResult
    data object NoBackupFound : RestoreResult
    data object WrongCode : RestoreResult
    data object OldFormat : RestoreResult
}

internal object BackupManager {
    private const val KEEP = 7
    private val STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT)

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
            .joinToString("") { "%02x".format(it) }

    /** Blocking. Uploads an encrypted copy if anything changed since the last backup. */
    fun backupNow(context: Context, token: String): BackupResult {
        val code = BackupState.code(context) ?: throw IOException("Backup recovery code is missing. Set up backup again.")
        val ledger: JSONObject
        val db = TrustStore.openTemporary(context)
        try {
            if (db.count() == 0L) return BackupResult.Skipped("Nothing to back up yet.")
            ledger = db.exportJson()
        } finally {
            db.close()
        }
        val count = ledger.getJSONArray("entries").length()
        val hash = sha256(ledger.toString())
        if (hash == BackupState.lastHash(context)) return BackupResult.Skipped("Up to date. No changes since the last backup.")

        val payload = JSONObject().put("v", 2).put("created", System.currentTimeMillis()).put("ledger", ledger)
            .toString().toByteArray(Charsets.UTF_8)
        val blob = BackupCrypto.encrypt(code, payload)
        val prefix = "dnt-backup-${BackupState.installId(context)}-"
        val api = DriveApi(token)
        api.upload(prefix + STAMP.format(ZonedDateTime.now()) + ".enc", blob)

        // Keep only the newest few backups made by this phone; never touch other phones' files.
        runCatching {
            api.list().filter { it.name.startsWith(prefix) }.drop(KEEP).forEach { api.delete(it.id) }
        }
        BackupState.record(context, true, "Backed up $count record(s).", hash)
        return BackupResult.Uploaded(count)
    }

    /** Blocking. Restores the newest backup that opens with [codeInput]; only into an empty ledger. */
    fun restore(context: Context, token: String, codeInput: String): RestoreResult {
        val api = DriveApi(token)
        val files = api.list().take(20)
        if (files.isEmpty()) return RestoreResult.NoBackupFound
        var sawFile = false
        var sawOldFormat = false
        for (f in files) {
            sawFile = true
            val plain = BackupCrypto.decrypt(codeInput, api.download(f.id)) ?: continue
            val ledger = JSONObject(plain.decodeToString()).optJSONObject("ledger")
            if (ledger == null) { sawOldFormat = true; continue }
            val n = TrustStore.get(context).importJson(ledger)
            if (n < 0) return RestoreResult.NotEmpty
            // From now on this phone uses the same recovery code, so one code covers all backups.
            val formatted = BackupCrypto.normalize(codeInput).chunked(4).joinToString("-")
            BackupState.saveCode(context, formatted)
            BackupState.record(context, false, "Restored $n record(s) from Google Drive.")
            return RestoreResult.Restored(n)
        }
        return when {
            sawOldFormat -> RestoreResult.OldFormat
            sawFile -> RestoreResult.WrongCode
            else -> RestoreResult.NoBackupFound
        }
    }
}

internal fun describeError(e: Throwable): String = when (e) {
    is DriveException -> e.message ?: "Google Drive error."
    is IOException -> "Could not reach Google Drive. Check the internet connection."
    else -> "Backup failed: ${e.message ?: e.javaClass.simpleName}"
}

// ───────────────────────────── Overnight schedule ─────────────────────────────

class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val c = applicationContext
        if (!BackupState.isEnabled(c)) return@withContext Result.success()
        when (val auth = DriveAccess.authorize(c)) {
            is DriveAuth.Ready -> try {
                val r = BackupManager.backupNow(c, auth.token)
                if (r is BackupResult.Skipped) BackupState.record(c, true, r.reason)
                Result.success()
            } catch (e: IOException) {
                BackupState.record(c, false, describeError(e))
                if (runAttemptCount < 3) Result.retry() else Result.success()
            } catch (e: Exception) {
                BackupState.record(c, false, describeError(e))
                Result.success()
            }
            is DriveAuth.NeedsConsent, is DriveAuth.NeedsAccountPicker, is DriveAuth.NeedsConsentIntent -> {
                BackupState.record(c, false, "Google needs you to approve access again. Open the app and tap BACK UP NOW.")
                Result.success()
            }
            is DriveAuth.Failed -> {
                BackupState.record(c, false, auth.message)
                if (runAttemptCount < 3) Result.retry() else Result.success()
            }
        }
    }
}

internal object BackupScheduler {
    private const val NAME = "nightly_drive_backup"
    private const val HOUR = 2

    /** Milliseconds from [now] until the next [hour]:00 local time. */
    fun msUntilNext(hour: Int, now: ZonedDateTime): Long {
        var next = now.withHour(hour).withMinute(0).withSecond(0).withNano(0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return Duration.between(now, next).toMillis()
    }

    private fun network() = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .setRequiresBatteryNotLow(true)
        .build()

    /** Every night at about 2 AM when online (Android may delay it slightly to save battery). */
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<BackupWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(msUntilNext(HOUR, ZonedDateTime.now()), TimeUnit.MILLISECONDS)
            .setConstraints(network())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun runOnce(context: Context) {
        val request = OneTimeWorkRequestBuilder<BackupWorker>().setConstraints(network()).build()
        WorkManager.getInstance(context.applicationContext).enqueue(request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(NAME)
    }
}

// ───────────────────────────── Screens ─────────────────────────────

@Composable
internal fun LightStatusBarEffect() {
    val view = LocalView.current
    SideEffect {
        (view.parent as? DialogWindowProvider)?.window?.let {
            WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = true
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java)
        ?.setPrimaryClip(ClipData.newPlainText("Recovery code", text))
}

/**
 * Connect a Google account, verify Drive works, switch on nightly backups and show the recovery
 * code. Used right after the PIN is created and again from the dashboard.
 */
@Composable
internal fun BackupSetupContent(onFinished: () -> Unit, onSkip: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val str = LocalStrings.current
    val setSuppressBackgroundLock = LocalSetSuppressBackgroundLock.current
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var code by remember { mutableStateOf<String?>(null) }
    var email by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }

    suspend fun connect(token: String, emailHint: String = "") {
        try {
            val who = withContext(Dispatchers.IO) {
                DriveApi(token).aboutEmail().ifBlank { emailHint }
            }
            val c = withContext(Dispatchers.IO) {
                BackupState.code(context) ?: BackupCrypto.newCode().also { BackupState.saveCode(context, it) }
            }
            BackupState.enable(context, who)
            BackupScheduler.schedule(context)
            email = who
            code = c
            error = ""
        } catch (e: DriveException) {
            if (e.code == 401) DriveAccess.clearToken(context, token)
            error = describeError(e)
        } catch (e: Exception) {
            error = describeError(e)
        }
    }

    var pendingLegacyEmail by remember { mutableStateOf("") }

    lateinit var handleAuth: suspend (DriveAuth) -> Unit

    val legacyConsentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        setSuppressBackgroundLock(false)
        val pickedEmail = pendingLegacyEmail
        pendingLegacyEmail = ""
        scope.launch {
            if (res.resultCode == Activity.RESULT_OK && pickedEmail.isNotBlank()) {
                busy = true
                handleAuth(withContext(Dispatchers.IO) { DriveAccess.authorizeLegacyAccount(context, pickedEmail) })
                busy = false
            } else {
                error = "Google sign-in was cancelled."
            }
        }
    }

    val accountPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        setSuppressBackgroundLock(false)
        val pickedEmail = res.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME).orEmpty()
        scope.launch {
            if (res.resultCode == Activity.RESULT_OK && pickedEmail.isNotBlank()) {
                busy = true
                handleAuth(withContext(Dispatchers.IO) { DriveAccess.authorizeLegacyAccount(context, pickedEmail) })
                busy = false
            } else {
                error = "Google sign-in was cancelled."
            }
        }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        setSuppressBackgroundLock(false)
        scope.launch {
            busy = true
            handleAuth(withContext(Dispatchers.IO) { DriveAccess.fromResult(context, res.resultCode, res.data) })
            busy = false
        }
    }

    handleAuth = { auth ->
        when (auth) {
            is DriveAuth.Ready -> connect(auth.token, auth.emailHint)
            is DriveAuth.NeedsConsent -> {
                setSuppressBackgroundLock(true)
                try {
                    launcher.launch(IntentSenderRequest.Builder(auth.intent.intentSender).build())
                } catch (e: Exception) {
                    setSuppressBackgroundLock(false)
                    error = describeError(e)
                }
            }
            is DriveAuth.NeedsAccountPicker -> {
                setSuppressBackgroundLock(true)
                try {
                    accountPickerLauncher.launch(auth.intent)
                } catch (e: Exception) {
                    setSuppressBackgroundLock(false)
                    error = describeError(e)
                }
            }
            is DriveAuth.NeedsConsentIntent -> {
                pendingLegacyEmail = auth.email
                setSuppressBackgroundLock(true)
                try {
                    legacyConsentLauncher.launch(auth.intent)
                } catch (e: Exception) {
                    pendingLegacyEmail = ""
                    setSuppressBackgroundLock(false)
                    error = describeError(e)
                }
            }
            is DriveAuth.Failed -> error = auth.message
        }
    }

    fun start() {
        if (busy) return
        scope.launch {
            busy = true
            error = ""
            handleAuth(withContext(Dispatchers.IO) { DriveAccess.authorize(context) })
            busy = false
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.CloudUpload, contentDescription = null, tint = Burgundy, modifier = Modifier.size(52.dp))
        Spacer(Modifier.height(14.dp))
        val current = code
        if (current == null) {
            Text(str.backupSetupTitle, fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Burgundy, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text(
                str.backupSetupSubtitle,
                color = Ink, fontSize = 16.sp, textAlign = TextAlign.Center
            )
            if (error.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(error, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(22.dp))
            Button(
                onClick = { start() },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(64.dp),
                shape = RoundedCornerShape(18.dp)
            ) { Text(if (busy) str.connecting else str.connectGoogle, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onSkip, enabled = !busy) { Text(str.skipForNow, color = Burgundy) }
        } else {
            Text(str.driveConnected, fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Teal, textAlign = TextAlign.Center)
            if (email.isNotBlank()) Text(email, color = Ink, fontSize = 15.sp)
            Spacer(Modifier.height(16.dp))
            Text(
                str.recoveryCodeWarning,
                color = Ink, fontSize = 15.sp, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    current, modifier = Modifier.fillMaxWidth().padding(18.dp),
                    fontFamily = FontFamily.Monospace, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    color = Burgundy, textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { copyToClipboard(context, current) }) { Text(str.copyCode, color = Burgundy) }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = saved, onCheckedChange = { saved = it })
                Text(str.savedCodeCheckbox, color = Ink)
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    BackupScheduler.runOnce(context)
                    onFinished()
                },
                enabled = saved,
                modifier = Modifier.fillMaxWidth().height(64.dp),
                shape = RoundedCornerShape(18.dp)
            ) { Text(str.finish, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

private sealed interface BackupOp {
    data object Backup : BackupOp
    data class Restore(val code: String) : BackupOp
}

/** Dashboard card: status, Back up now, Restore, recovery code. */
@Composable
internal fun BackupCard(onRestored: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val str = LocalStrings.current
    val setSuppressBackgroundLock = LocalSetSuppressBackgroundLock.current
    var enabled by remember { mutableStateOf(BackupState.isEnabled(context)) }
    var status by remember { mutableStateOf(BackupState.summary(context)) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var showSetup by remember { mutableStateOf(false) }
    var showRestore by remember { mutableStateOf(false) }
    var showCode by remember { mutableStateOf(false) }
    var pendingOp by remember { mutableStateOf<BackupOp?>(null) }

    suspend fun execute(op: BackupOp, token: String) {
        var restoredOk = false
        message = try {
            withContext(Dispatchers.IO) {
                when (op) {
                    BackupOp.Backup -> when (val r = BackupManager.backupNow(context, token)) {
                        is BackupResult.Uploaded -> str.t(
                            "Backed up ${r.records} record(s) to Google Drive.",
                            "Google Drive-இல் ${r.records} பதிவு(கள்) சேமிக்கப்பட்டன."
                        ).also { BackupState.record(context, true, it) }
                        is BackupResult.Skipped -> r.reason.also { BackupState.record(context, true, it) }
                    }
                    is BackupOp.Restore -> when (val r = BackupManager.restore(context, token, op.code)) {
                        is RestoreResult.Restored -> {
                            restoredOk = true
                            str.t(
                                "Restored ${r.records} record(s) from Google Drive.",
                                "Google Drive-இலிருந்து ${r.records} பதிவு(கள்) மீட்டெடுக்கப்பட்டன."
                            )
                        }
                        RestoreResult.NotEmpty -> str.t(
                            "This phone already has records. Restore only works on an empty ledger.",
                            "இந்தத் தொலைபேசியில் ஏற்கனவே பதிவுகள் உள்ளன. காலியான கணக்கில் மட்டுமே மீட்டெடுக்க முடியும்."
                        )
                        RestoreResult.NoBackupFound -> str.t(
                            "No backup was found in this Google account.",
                            "இந்த Google கணக்கில் காப்புப்பிரதி எதுவும் கிடைக்கவில்லை."
                        )
                        RestoreResult.WrongCode -> str.t(
                            "That recovery code does not open any backup. Check it and try again.",
                            "அந்த மீட்புக் குறியீடு எந்தக் காப்புப்பிரதியையும் திறக்கவில்லை. சரிபார்த்து மீண்டும் முயற்சிக்கவும்."
                        )
                        RestoreResult.OldFormat -> str.t(
                            "The backups found were made by an older app version and cannot be restored.",
                            "கிடைத்த காப்புப்பிரதிகள் பழைய பதிப்பால் உருவாக்கப்பட்டவை; மீட்டெடுக்க முடியாது."
                        )
                    }
                }
            }
        } catch (e: DriveException) {
            if (e.code == 401) DriveAccess.clearToken(context, token)
            describeError(e).also { BackupState.record(context, false, it) }
        } catch (e: Exception) {
            describeError(e).also { BackupState.record(context, false, it) }
        }
        status = BackupState.summary(context)
        if (restoredOk) onRestored()
    }

    var pendingLegacyEmail by remember { mutableStateOf("") }

    lateinit var handleCardAuth: suspend (BackupOp, DriveAuth) -> Unit

    val legacyConsentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        setSuppressBackgroundLock(false)
        val op = pendingOp
        val pickedEmail = pendingLegacyEmail
        pendingOp = null
        pendingLegacyEmail = ""
        scope.launch {
            if (op == null) return@launch
            if (res.resultCode == Activity.RESULT_OK && pickedEmail.isNotBlank()) {
                busy = true
                handleCardAuth(op, withContext(Dispatchers.IO) { DriveAccess.authorizeLegacyAccount(context, pickedEmail) })
                busy = false
            } else {
                message = "Google sign-in was cancelled."
            }
        }
    }

    val accountPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        setSuppressBackgroundLock(false)
        val op = pendingOp
        pendingOp = null
        val pickedEmail = res.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME).orEmpty()
        scope.launch {
            if (op == null) return@launch
            if (res.resultCode == Activity.RESULT_OK && pickedEmail.isNotBlank()) {
                busy = true
                handleCardAuth(op, withContext(Dispatchers.IO) { DriveAccess.authorizeLegacyAccount(context, pickedEmail) })
                busy = false
            } else {
                message = "Google sign-in was cancelled."
            }
        }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        setSuppressBackgroundLock(false)
        val op = pendingOp
        pendingOp = null
        scope.launch {
            if (op == null) return@launch
            busy = true
            handleCardAuth(op, withContext(Dispatchers.IO) { DriveAccess.fromResult(context, res.resultCode, res.data) })
            busy = false
        }
    }

    handleCardAuth = { op, auth ->
        when (auth) {
            is DriveAuth.Ready -> execute(op, auth.token)
            is DriveAuth.NeedsConsent -> {
                pendingOp = op
                setSuppressBackgroundLock(true)
                try {
                    launcher.launch(IntentSenderRequest.Builder(auth.intent.intentSender).build())
                } catch (e: Exception) {
                    pendingOp = null
                    setSuppressBackgroundLock(false)
                    message = describeError(e)
                }
            }
            is DriveAuth.NeedsAccountPicker -> {
                pendingOp = op
                setSuppressBackgroundLock(true)
                try {
                    accountPickerLauncher.launch(auth.intent)
                } catch (e: Exception) {
                    pendingOp = null
                    setSuppressBackgroundLock(false)
                    message = describeError(e)
                }
            }
            is DriveAuth.NeedsConsentIntent -> {
                pendingOp = op
                pendingLegacyEmail = auth.email
                setSuppressBackgroundLock(true)
                try {
                    legacyConsentLauncher.launch(auth.intent)
                } catch (e: Exception) {
                    pendingOp = null
                    pendingLegacyEmail = ""
                    setSuppressBackgroundLock(false)
                    message = describeError(e)
                }
            }
            is DriveAuth.Failed -> message = auth.message
        }
    }

    fun run(op: BackupOp) {
        if (busy) return
        scope.launch {
            busy = true
            message = ""
            handleCardAuth(op, withContext(Dispatchers.IO) { DriveAccess.authorize(context) })
            busy = false
        }
    }

    if (showSetup) {
        Dialog(
            onDismissRequest = { showSetup = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            LightStatusBarEffect()
            Surface(modifier = Modifier.fillMaxSize(), color = WarmIvory) {
                Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                    BackupSetupContent(
                        onFinished = {
                            showSetup = false
                            enabled = BackupState.isEnabled(context)
                            status = BackupState.summary(context)
                        },
                        onSkip = { showSetup = false }
                    )
                }
            }
        }
    }

    if (showRestore) {
        var typed by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRestore = false },
            title = { Text(str.restoreDialogTitle) },
            text = {
                Column {
                    Text(str.restoreDialogBody)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it.take(30) },
                        label = { Text(str.recoveryCodeLabel) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = BackupCrypto.isWellFormed(typed),
                    onClick = {
                        showRestore = false
                        run(BackupOp.Restore(typed))
                    }
                ) { Text(str.restore, color = Burgundy, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showRestore = false }) { Text(str.cancel) } }
        )
    }

    if (showCode) {
        val current = BackupState.code(context) ?: str.t("Not available", "கிடைக்கவில்லை")
        AlertDialog(
            onDismissRequest = { showCode = false },
            title = { Text(str.recoveryCodeTitle) },
            text = {
                Column {
                    Text(current, fontFamily = FontFamily.Monospace, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Burgundy)
                    Spacer(Modifier.height(8.dp))
                    Text(str.recoveryCodePrivateNote, fontSize = 13.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showCode = false }) { Text(str.close) } },
            dismissButton = { TextButton(onClick = { copyToClipboard(context, current) }) { Text(str.copy) } }
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(str.googleDriveBackupCardTitle, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            if (!enabled) {
                Text(str.backupNotSetup, color = Ink.copy(alpha = 0.8f), fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showSetup = true }, enabled = !busy, shape = RoundedCornerShape(14.dp)) {
                        Text(str.setupBackup, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = { showRestore = true }, enabled = !busy, shape = RoundedCornerShape(14.dp)) {
                        Text(if (busy) str.working else str.restore, color = Burgundy)
                    }
                }
            } else {
                val who = BackupState.email(context)
                Text(
                    str.t("Nightly at about 2 AM when online", "இணையம் உள்ளபோது இரவு சுமார் 2 மணிக்கு") +
                        if (who.isNotBlank()) " • $who" else "",
                    color = Ink.copy(alpha = 0.8f), fontSize = 14.sp
                )
                Text(status, color = Ink.copy(alpha = 0.8f), fontSize = 13.sp)
                if (message.isNotBlank()) Text(message, color = Teal, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { run(BackupOp.Backup) }, enabled = !busy, shape = RoundedCornerShape(14.dp)) {
                        Text(if (busy) str.working else str.backupNow, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = { showRestore = true }, enabled = !busy, shape = RoundedCornerShape(14.dp)) {
                        Text(str.restore, color = Burgundy)
                    }
                }
                Row {
                    TextButton(onClick = { showCode = true }) { Text(str.showRecoveryCode, color = Burgundy) }
                    TextButton(onClick = {
                        BackupState.disable(context)
                        BackupScheduler.cancel(context)
                        enabled = false
                    }) { Text(str.turnOff, color = Burgundy) }
                }
            }
            if (!enabled && message.isNotBlank()) Text(message, color = Teal, fontSize = 14.sp)
        }
    }
}
