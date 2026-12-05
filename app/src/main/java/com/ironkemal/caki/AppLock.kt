package com.ironkemal.caki

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner

/**
 * Uygulama kilidi: açıkken uygulamaya (ve gizli kasaya) girmek için parmak izi / yüz / ekran kilidi istenir.
 * Uygulama arka plana geçip [TIMEOUT_MS] süre geçince yeniden kilitlenir.
 */
object AppLock {
    private const val PREFS = "applock"
    private const val TIMEOUT_MS = 30_000L
    const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    /** Kilitli mi (kilit ekranı gösterilmeli mi)? */
    val locked = mutableStateOf(false)
    private var initialized = false
    private var backgroundAt = 0L

    fun isEnabled(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("on", false)

    fun setEnabled(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
        if (!on) locked.value = false
    }

    /** Cihazda ekran kilidi / biyometri var mı? Yoksa null değil, açıklama döner. */
    fun unavailableReason(context: Context): String? = when (BiometricManager.from(context).canAuthenticate(AUTHENTICATORS)) {
        BiometricManager.BIOMETRIC_SUCCESS -> null
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
            "Önce telefonun Ayarlar'ından ekran kilidi (PIN, desen ya da parmak izi) tanımlayın."
        else -> "Bu cihazda kilit doğrulaması kullanılamıyor."
    }

    /** İlk çağrıda uygulamanın ön/arka plan geçişlerini izlemeye başlar. */
    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val app = context.applicationContext
        locked.value = isEnabled(app)
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) { backgroundAt = System.currentTimeMillis() }
            override fun onStart(owner: LifecycleOwner) {
                if (isEnabled(app) && backgroundAt > 0 && System.currentTimeMillis() - backgroundAt > TIMEOUT_MS) {
                    locked.value = true
                }
            }
        })
    }

    /** Kimlik doğrulama penceresini gösterir. */
    fun authenticate(
        activity: FragmentActivity, title: String, subtitle: String? = null,
        onSuccess: () -> Unit, onFail: (String?) -> Unit = {},
    ) {
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                onFail(if (errorCode == BiometricPrompt.ERROR_USER_CANCELED || errorCode == BiometricPrompt.ERROR_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON) null else errString.toString())
            }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .apply { if (subtitle != null) setSubtitle(subtitle) }
            .setAllowedAuthenticators(AUTHENTICATORS)
            .build()
        prompt.authenticate(info)
    }

    fun unlock(activity: FragmentActivity) {
        authenticate(activity, "${AppInfo.NAME} kilitli", "Devam etmek için kimliğinizi doğrulayın",
            onSuccess = { locked.value = false })
    }
}
