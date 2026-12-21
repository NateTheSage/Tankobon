package me.devsaki.hentoid.core

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings.ACTION_BIOMETRIC_ENROLL
import android.provider.Settings.ACTION_SECURITY_SETTINGS
import android.provider.Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import me.devsaki.hentoid.R
import timber.log.Timber

fun <T : Fragment> T.withArguments(bundleBlock: Bundle.() -> Unit): T {
    arguments = Bundle().apply(bundleBlock)
    return this
}

/**
 * Biometric authentication request.
 *
 * Tankobon : uses the AOSP androidx.biometric library instead of dev.skomlach:biometric,
 * which pulled in proprietary vendor SDKs and permissions. The system prompt picks the
 * modality (fingerprint, face, iris) itself; [type] is only kept for logging.
 */
data class BiometricAuthRequest(
    val api: Int = BIOMETRIC_WEAK,
    val type: String = "auto"
)

fun FragmentActivity.startBiometric(
    biometricAuthRequest: BiometricAuthRequest,
    lock: Boolean,
    resultHandler: Consumer<Boolean>,
) {
    val authenticators = biometricAuthRequest.api
    when (val status = BiometricManager.from(this).canAuthenticate(authenticators)) {
        BiometricManager.BIOMETRIC_SUCCESS -> Unit

        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
            val opened = openBiometricSettings(authenticators)
            showAlertDialog(
                this,
                "No enrolled biometric\nTrying to open system settings - $opened"
            )
            resultHandler.invoke(false)
            return
        }

        else -> {
            showAlertDialog(this, "Biometric authentication unavailable (status $status)")
            resultHandler.invoke(false)
            return
        }
    }

    Timber.d("CheckBiometric.start() for %s", biometricAuthRequest)
    val prompt = BiometricPrompt(
        this,
        ContextCompat.getMainExecutor(this),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                resultHandler.invoke(true)
            }

            // Terminal : user cancelled, lockout, hardware error...
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                Timber.d("CheckBiometric.onAuthenticationError() - %d %s", errorCode, errString)
                if (errorCode == BiometricPrompt.ERROR_LOCKOUT
                    || errorCode == BiometricPrompt.ERROR_LOCKOUT_PERMANENT
                ) showAlertDialog(this@startBiometric, errString.toString())
                resultHandler.invoke(false)
            }

            // Non-terminal : a single rejected attempt; the prompt stays open
            override fun onAuthenticationFailed() {
                Timber.d("CheckBiometric.onAuthenticationFailed()")
            }
        })

    val promptInfo = BiometricPrompt.PromptInfo.Builder()
        .setTitle(getString(R.string.biometric_dialog_title))
        .setSubtitle(getString(if (lock) R.string.biometric_dialog_subtitle_lock else R.string.biometric_dialog_subtitle_unlock))
        .setNegativeButtonText(getString(android.R.string.cancel))
        .setAllowedAuthenticators(authenticators)
        .build()

    prompt.authenticate(promptInfo)
}

private fun Context.openBiometricSettings(authenticators: Int): Boolean {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
        Intent(ACTION_BIOMETRIC_ENROLL).putExtra(EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED, authenticators)
    else Intent(ACTION_SECURITY_SETTINGS)
    return try {
        startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        Timber.w(e)
        false
    }
}

private fun showAlertDialog(context: Context, msg: String) {
    AlertDialog.Builder(context).setTitle(R.string.error).setMessage(msg)
        .setNegativeButton(android.R.string.cancel, null).show()
}

object BiometricsHelper {
    /**
     * Returns a request if the device can perform biometric authentication, null otherwise
     */
    fun detectBestBiometric(): BiometricAuthRequest? {
        val request = BiometricAuthRequest()
        val status = BiometricManager.from(HentoidApp.getInstance())
            .canAuthenticate(request.api)
        return if (status == BiometricManager.BIOMETRIC_SUCCESS) request else null
    }
}
