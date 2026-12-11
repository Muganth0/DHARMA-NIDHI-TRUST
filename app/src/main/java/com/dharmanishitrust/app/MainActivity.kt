package com.dharmanishitrust.app

import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

internal val Burgundy = Color(0xFF68172B)
internal val AntiqueGold = Color(0xFFC8952E)
internal val WarmIvory = Color(0xFFF8F3E9)
internal val Ink = Color(0xFF26313D)
internal val Teal = Color(0xFF086B62)

class MainActivity : FragmentActivity() {
    var interactionEpoch by mutableIntStateOf(0)
        private set

    override fun onUserInteraction() {
        super.onUserInteraction()
        interactionEpoch++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Hide financial data from screenshots / recent-apps thumbnails in release builds.
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        }
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Burgundy,
                    secondary = AntiqueGold,
                    background = WarmIvory,
                    surface = Color.White,
                    onPrimary = Color.White,
                    onBackground = Ink
                )
            ) {
                TrustApp(
                    activity = this,
                    pinExists = PinVault.hasPin(this),
                    onSavePin = { pin -> PinVault.savePin(this, pin) },
                    onCheckPin = { pin -> PinVault.verifyPin(this, pin) }
                )
            }
        }
    }
}

private enum class AppPage { Splash, SetupPin, SetupBackup, Login, Dashboard }

@Composable
internal fun LanguageToggleChip(lang: AppLang, onToggle: () -> Unit) {
    OutlinedButton(
        onClick = onToggle,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        modifier = Modifier.height(36.dp)
    ) {
        Text(lang.toggleLabel, color = Burgundy, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TrustApp(
    activity: MainActivity,
    pinExists: Boolean,
    onSavePin: (String) -> Unit,
    onCheckPin: (String) -> Boolean
) {
    var lang by remember { mutableStateOf(LangPrefs.get(activity)) }
    val strings = remember(lang) { TrustStrings(lang) }
    fun toggleLang() {
        val next = if (lang == AppLang.EN) AppLang.TA else AppLang.EN
        lang = next
        LangPrefs.set(activity, next)
    }

    var suppressBackgroundLock by remember { mutableStateOf(false) }

    CompositionLocalProvider(
        LocalAppLang provides lang,
        LocalStrings provides strings,
        LocalSetSuppressBackgroundLock provides { suppressBackgroundLock = it }
    ) {
        val s = LocalStrings.current
        var page by remember { mutableStateOf(AppPage.Splash) }
        var pin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var error by remember { mutableStateOf("") }
        var authenticated by remember { mutableStateOf(false) }
        var backgroundedWhileAuthenticated by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var showResetDialog by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val lifecycleOwner = LocalLifecycleOwner.current

        if (showResetDialog) {
            AlertDialog(
                onDismissRequest = { showResetDialog = false },
                title = { Text(s.resetDialogTitle) },
                text = { Text(s.resetDialogBody) },
                confirmButton = {
                    TextButton(onClick = {
                        showResetDialog = false
                        scope.launch {
                            busy = true
                            withContext(Dispatchers.IO) { PinVault.reset(activity) }
                            busy = false
                            pin = ""
                            confirmPin = ""
                            error = ""
                            page = AppPage.SetupPin
                        }
                    }) { Text(s.eraseAndReset, color = Burgundy, fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { showResetDialog = false }) { Text(s.cancel) }
                }
            )
        }

        DisposableEffect(lifecycleOwner, authenticated, lang) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_STOP -> if (authenticated && !suppressBackgroundLock) {
                        backgroundedWhileAuthenticated = true
                    }
                    Lifecycle.Event.ON_START -> {
                        suppressBackgroundLock = false
                        if (authenticated && backgroundedWhileAuthenticated) {
                            authenticated = false
                            page = AppPage.Login
                            pin = ""
                            backgroundedWhileAuthenticated = false
                            error = s.lockedBackground
                        }
                    }
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        LaunchedEffect(authenticated, activity.interactionEpoch) {
            if (authenticated) {
                delay(5.minutes)
                if (authenticated) {
                    authenticated = false
                    page = AppPage.Login
                    pin = ""
                    error = s.lockedIdle
                }
            }
        }

        // Close the encrypted database whenever the app is locked.
        LaunchedEffect(authenticated) {
            if (!authenticated) withContext(Dispatchers.IO) { TrustStore.close() }
        }

        // Make sure the nightly backup job exists (it is kept across restarts and reboots).
        LaunchedEffect(Unit) {
            if (BackupState.isEnabled(activity)) BackupScheduler.schedule(activity)
        }

        LaunchedEffect(Unit) {
            delay(2300.milliseconds)
            page = if (pinExists) AppPage.Login else AppPage.SetupPin
        }

        Surface(modifier = Modifier.fillMaxSize(), color = WarmIvory) {
          Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            when (page) {
                AppPage.Splash -> SplashScreen()
                AppPage.SetupPin -> PinSetupScreen(
                    lang = lang,
                    onToggleLang = ::toggleLang,
                    pin = pin,
                    onPinChange = { pin = it; error = "" },
                    confirmPin = confirmPin,
                    onConfirmChange = { confirmPin = it; error = "" },
                    error = error,
                    onContinue = {
                        when {
                            pin.length < 6 -> error = s.pinTooShort
                            pin != confirmPin -> error = s.pinMismatch
                            busy -> Unit
                            else -> scope.launch {
                                busy = true
                                val chosen = pin
                                val saved = withContext(Dispatchers.Default) {
                                    runCatching { onSavePin(chosen) }.isSuccess
                                }
                                busy = false
                                if (saved) {
                                    pin = ""
                                    confirmPin = ""
                                    error = ""
                                    page = AppPage.SetupBackup
                                } else {
                                    error = s.pinSaveFailed
                                }
                            }
                        }
                    }
                )
                AppPage.SetupBackup -> BackupSetupContent(
                    onFinished = { page = AppPage.Login },
                    onSkip = { page = AppPage.Login }
                )
                AppPage.Login -> LoginScreen(
                    lang = lang,
                    onToggleLang = ::toggleLang,
                    pin = pin,
                    onPinChange = { pin = it; error = "" },
                    error = error,
                    biometricAvailable = biometricReady(activity),
                    onForgotPin = { showResetDialog = true },
                    onLogin = {
                        val waitMs = PinVault.lockRemainingMs(activity)
                        if (busy) {
                            // verification already in progress
                        } else if (waitMs > 0) {
                            error = s.lockoutMessage(waitMs)
                            pin = ""
                        } else scope.launch {
                            busy = true
                            val attempt = pin
                            val ok = withContext(Dispatchers.Default) { onCheckPin(attempt) }
                            busy = false
                            if (ok) {
                                PinVault.clearFailures(activity)
                                authenticated = true
                                page = AppPage.Dashboard
                                pin = ""
                                error = ""
                            } else {
                                PinVault.recordFailure(activity)
                                val lockMs = PinVault.lockRemainingMs(activity)
                                error = if (lockMs > 0) s.lockoutMessage(lockMs) else
                                    s.wrongPinAttempts(PinVault.attemptsLeft(activity))
                                pin = ""
                            }
                        }
                    },
                    onBiometric = {
                        showBiometricPrompt(
                            activity = activity,
                            strings = s,
                            onSuccess = {
                                authenticated = true
                                page = AppPage.Dashboard
                                error = ""
                            },
                            onFailure = { error = it }
                        )
                    }
                )
                AppPage.Dashboard -> {
                    if (authenticated) DashboardScreen(
                        onLock = {
                            authenticated = false
                            page = AppPage.Login
                            pin = ""
                        },
                        onToggleLang = ::toggleLang
                    ) else {
                        LaunchedEffect(Unit) { page = AppPage.Login }
                    }
                }
            }
          }
        }
    }
}

@Composable
private fun SplashScreen() {
    val s = LocalStrings.current
    var reveal by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { reveal = true }
    val scale by animateFloatAsState(
        targetValue = if (reveal) 1f else 0.78f,
        animationSpec = tween(900),
        label = "logoScale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (reveal) 1f else 0f,
        animationSpec = tween(1100),
        label = "logoAlpha"
    )
    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(R.drawable.dharma_nidhi_logo),
            contentDescription = "Dharma Nidhi Trust logo",
            modifier = Modifier.size(230.dp).scale(scale).alpha(alpha)
        )
        Spacer(Modifier.height(20.dp))
        Text(
            s.appTitle,
            color = Burgundy,
            fontSize = 25.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.alpha(alpha)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            s.trustTagline,
            color = Ink,
            fontSize = 14.sp,
            modifier = Modifier.alpha(alpha)
        )
        Spacer(Modifier.height(28.dp))
        LinearProgressIndicator(
            modifier = Modifier.width(100.dp),
            color = AntiqueGold,
            trackColor = AntiqueGold.copy(alpha = 0.18f)
        )
    }
}

@Composable
private fun PinSetupScreen(
    lang: AppLang,
    onToggleLang: () -> Unit,
    pin: String,
    onPinChange: (String) -> Unit,
    confirmPin: String,
    onConfirmChange: (String) -> Unit,
    error: String,
    onContinue: () -> Unit
) {
    val s = LocalStrings.current
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            LanguageToggleChip(lang, onToggleLang)
        }
        Spacer(Modifier.weight(1f))
        Icon(Icons.Default.Lock, contentDescription = null, tint = Burgundy, modifier = Modifier.size(52.dp))
        Spacer(Modifier.height(16.dp))
        Text(s.createPinTitle, fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Burgundy)
        Text(s.createPinSubtitle, color = Ink, fontSize = 16.sp)
        Spacer(Modifier.height(26.dp))
        PinField(s.createPinLabel, pin, onPinChange, ImeAction.Next) {}
        Spacer(Modifier.height(12.dp))
        PinField(s.confirmPinLabel, confirmPin, onConfirmChange, ImeAction.Done, onContinue)
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp))
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth().height(64.dp),
            shape = RoundedCornerShape(18.dp)
        ) { Text(s.savePinContinue, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(12.dp))
        Text(s.biometricHintAfterSetup, color = Ink.copy(alpha = 0.7f), fontSize = 13.sp)
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun LoginScreen(
    lang: AppLang,
    onToggleLang: () -> Unit,
    pin: String,
    onPinChange: (String) -> Unit,
    error: String,
    biometricAvailable: Boolean,
    onLogin: () -> Unit,
    onBiometric: () -> Unit,
    onForgotPin: () -> Unit
) {
    val s = LocalStrings.current
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            LanguageToggleChip(lang, onToggleLang)
        }
        Spacer(Modifier.weight(1f))
        Image(
            painter = painterResource(R.drawable.dharma_nidhi_logo),
            contentDescription = "Dharma Nidhi Trust",
            modifier = Modifier.size(116.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(s.welcomeBack, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Burgundy)
        Text(s.adminSignIn, color = Ink, fontSize = 16.sp)
        Spacer(Modifier.height(28.dp))
        PinField(s.enterPinLabel, pin, onPinChange, ImeAction.Done, onLogin)
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp))
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = onLogin,
            modifier = Modifier.fillMaxWidth().height(64.dp),
            shape = RoundedCornerShape(18.dp)
        ) { Text(s.login, fontSize = 19.sp, fontWeight = FontWeight.Bold) }
        if (biometricAvailable) {
            Spacer(Modifier.height(16.dp))
            OutlinedButton(
                onClick = onBiometric,
                modifier = Modifier.fillMaxWidth().height(64.dp),
                shape = RoundedCornerShape(18.dp)
            ) {
                Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(10.dp))
                Text(s.unlockWithBiometrics, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(s.fingerprintFallback, color = Ink.copy(alpha = 0.7f), fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onForgotPin) { Text(s.forgotPinReset, color = Burgundy) }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun PinField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    imeAction: ImeAction,
    onAction: () -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = { next -> onValueChange(next.filter(Char::isDigit).take(8)) },
        label = { Text(label, fontSize = 15.sp) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onAction() }, onNext = { }),
        textStyle = LocalTextStyle.current.copy(fontSize = 22.sp),
        shape = RoundedCornerShape(14.dp)
    )
}

private fun biometricReady(activity: FragmentActivity): Boolean {
    val manager = BiometricManager.from(activity)
    return manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
}

private fun showBiometricPrompt(
    activity: FragmentActivity,
    strings: TrustStrings,
    onSuccess: () -> Unit,
    onFailure: (String) -> Unit
) {
    val prompt = BiometricPrompt(
        activity,
        ContextCompat.getMainExecutor(activity),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                    errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_CANCELED) onFailure("") else onFailure(errString.toString())
            }
            override fun onAuthenticationFailed() {
                onFailure(strings.biometricFailed)
            }
        }
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(strings.biometricTitle)
        .setSubtitle(strings.biometricSubtitle)
        .setAllowedAuthenticators(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
        )
        .setNegativeButtonText(strings.biometricNegative)
        .build()
    prompt.authenticate(info)
}

/**
 * PIN hash is encrypted with an AES key held in Android Keystore.
 * This is a local starter implementation; production hardening and recovery
 * procedures must be completed before real financial data is stored.
 */
internal object PinVault {
    private const val PREFS = "trust_secure_auth"
    private const val VALUE = "encrypted_pin_record"
    private const val KEY_ALIAS = "dharma_nidhi_pin_key"

    private const val FAILS = "failed_attempts"
    private const val LOCK_UNTIL = "lock_until_ms"
    private const val FREE_ATTEMPTS = 5

    fun hasPin(activity: FragmentActivity): Boolean =
        activity.getSharedPreferences(PREFS, 0).contains(VALUE)

    /** Milliseconds of lockout still remaining (0 when not locked). */
    fun lockRemainingMs(activity: FragmentActivity): Long {
        val until = activity.getSharedPreferences(PREFS, 0).getLong(LOCK_UNTIL, 0L)
        return (until - System.currentTimeMillis()).coerceAtLeast(0L)
    }

    fun attemptsLeft(activity: FragmentActivity): Int {
        val fails = activity.getSharedPreferences(PREFS, 0).getInt(FAILS, 0)
        return (FREE_ATTEMPTS - fails).coerceAtLeast(0)
    }

    /** After 5 wrong PINs: lock 30s, doubling each further failure, capped at 15 minutes. */
    fun recordFailure(activity: FragmentActivity) {
        val prefs = activity.getSharedPreferences(PREFS, 0)
        val fails = prefs.getInt(FAILS, 0) + 1
        prefs.edit {
            putInt(FAILS, fails)
            if (fails >= FREE_ATTEMPTS) {
                val steps = (fails - FREE_ATTEMPTS).coerceAtMost(5)
                val lockMs = (30_000L shl steps).coerceAtMost(15 * 60_000L)
                putLong(LOCK_UNTIL, System.currentTimeMillis() + lockMs)
            }
        }
    }

    fun clearFailures(activity: FragmentActivity) {
        activity.getSharedPreferences(PREFS, 0).edit { remove(FAILS).remove(LOCK_UNTIL) }
    }

    /** Encrypts bytes with the Keystore key (used to protect the database passphrase). */
    fun wrap(data: ByteArray): ByteArray = encrypt(data)

    fun unwrap(data: ByteArray): ByteArray = decrypt(data)

    /**
     * Removes the PIN record, counters, ALL stored trust records and the Keystore key so a new
     * PIN can be created. Records are wiped first because they cannot be read without the key.
     */
    fun reset(activity: FragmentActivity) {
        // Stop nightly backups and forget the Drive link/recovery code. Backups already stored in
        // Google Drive are NOT deleted, so they can still be restored with the old recovery code.
        runCatching { BackupScheduler.cancel(activity) }
        BackupState.clear(activity)
        TrustStore.wipe(activity)
        activity.getSharedPreferences(PREFS, 0).edit { clear() }
        runCatching {
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(KEY_ALIAS)
        }
    }

    fun savePin(activity: FragmentActivity, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = derive(pin, salt)
        val payload = ByteBuffer.allocate(4 + salt.size + hash.size)
            .putInt(salt.size).put(salt).put(hash).array()
        val encrypted = encrypt(payload)
        activity.getSharedPreferences(PREFS, 0).edit {
            putString(VALUE, android.util.Base64.encodeToString(encrypted, android.util.Base64.NO_WRAP))
        }
    }

    fun verifyPin(activity: FragmentActivity, pin: String): Boolean {
        val encoded = activity.getSharedPreferences(PREFS, 0).getString(VALUE, null) ?: return false
        return try {
            val raw = decrypt(android.util.Base64.decode(encoded, android.util.Base64.NO_WRAP))
            val buffer = ByteBuffer.wrap(raw)
            val saltLength = buffer.int
            require(saltLength in 8..32)
            val salt = ByteArray(saltLength).also(buffer::get)
            val expected = ByteArray(buffer.remaining()).also(buffer::get)
            val actual = derive(pin, salt)
            java.security.MessageDigest.isEqual(expected, actual)
        } catch (_: Exception) {
            false
        }
    }

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 150_000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun encrypt(data: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(data)
        return ByteBuffer.allocate(4 + iv.size + encrypted.size)
            .putInt(iv.size).put(iv).put(encrypted).array()
    }

    private fun decrypt(data: ByteArray): ByteArray {
        val buffer = ByteBuffer.wrap(data)
        val ivLength = buffer.int
        require(ivLength in 12..16)
        val iv = ByteArray(ivLength).also(buffer::get)
        val ciphertext = ByteArray(buffer.remaining()).also(buffer::get)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }
}
