package me.devsaki.hentoid.fragments.pin

import android.os.Bundle
import androidx.preference.CheckBoxPreference
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import me.devsaki.hentoid.R
import me.devsaki.hentoid.core.BiometricAuthRequest
import me.devsaki.hentoid.core.BiometricsHelper
import me.devsaki.hentoid.core.HentoidApp
import me.devsaki.hentoid.core.startBiometric
import me.devsaki.hentoid.util.PinHelper
import me.devsaki.hentoid.util.Settings
import me.devsaki.hentoid.util.snack

/**
 * App Lock settings, shown as a preference screen to match the rest of the settings
 */
class LockSettingsFragment : PreferenceFragmentCompat(), DeactivatePinDialogFragment.Parent,
    ResetPinDialogFragment.Parent, ActivatePinDialogFragment.Parent {

    private var initialLockType: Int = 0

    private val lockTypePref get() = findPreference<ListPreference>(KEY_TYPE)
    private val lockOnRestorePref get() = findPreference<CheckBoxPreference>(KEY_ON_RESTORE)
    private val lockTimerPref get() = findPreference<ListPreference>(KEY_TIMER)
    private val resetPinPref get() = findPreference<Preference>(KEY_RESET_PIN)

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.preferences_app_lock, rootKey)
        // The shared string carries a line break meant for the old two-line switch
        lockOnRestorePref?.title = getString(R.string.pin_lock_on_restore).replace('\n', ' ')

        lockTypePref?.setOnPreferenceChangeListener { _, value ->
            // The value is only kept once the PIN or biometric flow succeeds (see refresh)
            onLockTypeChanged((value as String).toInt())
            false
        }
        lockOnRestorePref?.setOnPreferenceChangeListener { _, value ->
            onLockOnAppRestoreClick(value as Boolean)
            true
        }
        lockTimerPref?.setOnPreferenceChangeListener { _, value ->
            Settings.lockTimer = (value as String).toInt()
            true
        }
        resetPinPref?.setOnPreferenceClickListener {
            onResetClick()
            true
        }
        refresh()
    }

    private fun refresh() {
        val newLockType = Settings.lockType
        initialLockType = newLockType
        val lockOnAppRestoredEnabled = Settings.lockOnAppRestore
        lockTypePref?.value = newLockType.toString()
        lockOnRestorePref?.apply {
            isVisible = newLockType > 0
            isChecked = lockOnAppRestoredEnabled
        }
        lockTimerPref?.apply {
            isVisible = newLockType > 0 && lockOnAppRestoredEnabled
            value = Settings.lockTimer.toString()
        }
        resetPinPref?.isVisible = 1 == newLockType
    }

    override fun onPinDeactivateSuccess() {
        refresh()
        snack(R.string.app_lock_disabled)
    }

    override fun onPinDeactivateCancel() {
        refresh()
    }

    override fun onPinResetSuccess() {
        snack(R.string.pin_reset_success)
    }

    override fun onPinActivateSuccess() {
        refresh()
        snack(R.string.app_lock_enable)
        HentoidApp.setUnlocked(true) // Now that PIN lock is enabled, the app needs to be marked as currently unlocked to avoid showing an unnecessary PIN dialog at next navigation action
    }

    override fun onPinActivateCancel() {
        refresh()
    }

    private fun onBiometricsActivateSuccess(result: Boolean) {
        if (result) {
            Settings.lockType = 2
            PinHelper.clearPin()
        }
        refresh()
    }

    private fun onBiometricsDeactivateSuccess(result: Boolean) {
        if (result) {
            Settings.lockType = 0
            snack(R.string.app_lock_disabled)
        }
        refresh()
    }

    private fun onLockTypeChanged(index: Int) {
        if (0 == index) { // Off
            if (1 == initialLockType) DeactivatePinDialogFragment().show(childFragmentManager, null)
            else if (2 == initialLockType) {
                val bestBM = BiometricsHelper.detectBestBiometric()
                if (bestBM != null) {
                    activity?.startBiometric(
                        BiometricAuthRequest(bestBM.api, bestBM.type), true,
                        this::onBiometricsDeactivateSuccess
                    )
                }
            }
        } else if (index != initialLockType) {
            if (1 == index) { // PIN
                ActivatePinDialogFragment().show(childFragmentManager, null)
            } else { // Biometrics
                val bestBM = BiometricsHelper.detectBestBiometric()
                if (bestBM != null) {
                    activity?.startBiometric(
                        BiometricAuthRequest(bestBM.api, bestBM.type), true,
                        this::onBiometricsActivateSuccess
                    )
                } else {
                    refresh()
                    snack(R.string.app_lock_biometrics_fail, true)
                }
            }
        }
    }

    private fun onLockOnAppRestoreClick(newValue: Boolean) {
        Settings.lockOnAppRestore = newValue
        lockTimerPref?.isVisible = newValue
    }

    private fun onResetClick() {
        val fragment = ResetPinDialogFragment()
        fragment.show(childFragmentManager, null)
    }

    companion object {
        private const val KEY_TYPE = "app_lock_type"
        private const val KEY_ON_RESTORE = "app_lock_on_restore"
        private const val KEY_TIMER = "app_lock_timer"
        private const val KEY_RESET_PIN = "app_lock_reset_pin"
    }
}
