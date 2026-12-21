package me.devsaki.hentoid.ui

import android.content.Intent
import android.net.Uri
import androidx.appcompat.app.AlertDialog
import androidx.preference.CheckBoxPreference
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.recyclerview.widget.RecyclerView
import me.devsaki.hentoid.R
import me.devsaki.hentoid.activities.AboutActivity
import me.devsaki.hentoid.activities.LibraryActivity
import me.devsaki.hentoid.activities.ReaderActivity
import me.devsaki.hentoid.activities.UnlockActivity
import me.devsaki.hentoid.activities.bundles.ReaderActivityBundle
import me.devsaki.hentoid.activities.settings.SettingsActivity
import me.devsaki.hentoid.activities.settings.SettingsPinActivity
import me.devsaki.hentoid.fragments.pin.DeactivatePinDialogFragment
import me.devsaki.hentoid.fragments.pin.LockSettingsFragment
import me.devsaki.hentoid.core.HentoidApp
import me.devsaki.hentoid.enums.StorageLocation
import me.devsaki.hentoid.fragments.settings.SettingsFragment
import me.devsaki.hentoid.util.LogInfo
import me.devsaki.hentoid.util.PinHelper
import me.devsaki.hentoid.util.SecretStore
import me.devsaki.hentoid.util.Settings
import me.devsaki.hentoid.util.writeLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast
import java.io.File
import javax.crypto.KeyGenerator

/**
 * Tankobon : user flows through the real screens (Robolectric)
 */
@RunWith(RobolectricTestRunner::class)
class FlowsTest : ScreenTestBase() {

    @Test
    fun `tapping a book in the library opens it in the reader`() {
        val library = TestLibrary(context).build(nbBooks = 2, nbQueued = 0)
        launch<LibraryActivity>().use { scenario ->
            scenario.onActivity { activity ->
                val list = activity.findViewById<RecyclerView>(R.id.recycler_view)
                settle(5000) { (list.adapter?.itemCount ?: 0) == 2 }
                list.measure(0, 0)
                list.layout(0, 0, 1080, 1920)
                val holder = list.findViewHolderForAdapterPosition(0)
                assertNotNull("first book not drawn", holder)
                holder!!.itemView.performClick()
                settle()
                val started = shadowOf(activity).nextStartedActivity
                assertNotNull("nothing opened", started)
                assertEquals(ReaderActivity::class.java.name, started.component?.className)
                val opened = ReaderActivityBundle(started.extras!!).contentId
                assertTrue(library.books.any { it.id == opened })
            }
        }
        assertNoMainThreadQueries()
    }

    @Test
    fun `the app lock screen is a settings screen`() {
        PinHelper.setPin("1234")
        Settings.lockType = 1
        Settings.lockOnAppRestore = true
        Settings.lockTimer = Settings.Value.LOCK_TIMER_30S
        HentoidApp.setUnlocked(true)
        launch<SettingsPinActivity>().use { scenario ->
            scenario.onActivity { activity ->
                // Same frame as the other settings screens
                assertEquals(context.getString(R.string.title_activity_app_lock), activity.supportActionBar?.title)
                val fragment = activity.supportFragmentManager.fragments
                    .filterIsInstance<LockSettingsFragment>().single()
                val type = fragment.findPreference<ListPreference>("app_lock_type")!!
                val onRestore = fragment.findPreference<CheckBoxPreference>("app_lock_on_restore")!!
                val timer = fragment.findPreference<ListPreference>("app_lock_timer")!!
                val reset = fragment.findPreference<Preference>("app_lock_reset_pin")!!
                assertEquals(context.getString(R.string.lock_type_pin), type.summary.toString())
                assertTrue(onRestore.isVisible && onRestore.isChecked)
                assertFalse(onRestore.title.toString().contains('\n'))
                assertTrue(timer.isVisible && reset.isVisible)
                assertEquals(context.getString(R.string.pref_lock_timer_entries_3), timer.summary.toString())

                // Changing the timer and the restore lock goes to Settings
                if (timer.callChangeListener("3")) timer.value = "3"
                assertEquals(Settings.Value.LOCK_TIMER_1M, Settings.lockTimer)
                if (onRestore.callChangeListener(false)) onRestore.isChecked = false
                assertFalse(Settings.lockOnAppRestore)
                assertFalse(timer.isVisible)

                // Turning the lock off asks for the PIN first and keeps it on until then
                assertFalse(type.callChangeListener("0"))
                fragment.childFragmentManager.executePendingTransactions()
                assertTrue(fragment.childFragmentManager.fragments.any { it is DeactivatePinDialogFragment })
                assertEquals("1", type.value)
                assertEquals(1, Settings.lockType)
            }
        }
    }

    @Test
    fun `a locked app asks for the PIN before showing the library`() {
        PinHelper.setPin("1234")
        Settings.lockType = 1
        HentoidApp.setUnlocked(false)
        // The library closes itself while it starts, so it is driven directly
        val locked = Robolectric.buildActivity(LibraryActivity::class.java).create()
        val started = shadowOf(locked.get()).nextStartedActivity
        assertNotNull("no unlock screen", started)
        assertEquals(UnlockActivity::class.java.name, started.component?.className)
        @Suppress("DEPRECATION")
        val target = started.getParcelableExtra<Intent>(UnlockActivity.EXTRA_INTENT)
        assertEquals(LibraryActivity::class.java.name, target?.component?.className)
        assertTrue("library not closed behind the unlock screen", locked.get().isFinishing)
        locked.destroy()
        settle()
        // Unlocked: the library shows
        HentoidApp.setUnlocked(true)
        launch<LibraryActivity>().use { scenario ->
            assertEquals(androidx.lifecycle.Lifecycle.State.RESUMED, scenario.state)
        }
        Settings.lockType = 0
        PinHelper.clearPin()
    }

    @Test
    fun `a library from the ObjectBox version offers to rebuild it`() {
        // What an update from the ObjectBox-based Hendroid leaves behind
        File(context.filesDir, "objectbox/objectbox").apply { mkdirs() }
            .resolve("data.mdb").writeBytes(ByteArray(4096))
        Settings.setStorageUri(StorageLocation.PRIMARY_1, TestLibrary.treeUri("root"))
        launch<LibraryActivity>().use {
            val dialog = ShadowDialog.getLatestDialog() as? AlertDialog
            assertNotNull("no rebuild prompt", dialog)
            assertTrue(dialog!!.isShowing)
            assertEquals(
                context.getString(R.string.tankobon_rebuild_title),
                shadowOf(dialog).title.toString()
            )
            // Later: the prompt goes away for now
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
            settle()
            assertFalse(dialog.isShowing)
        }
    }

    @Test
    fun `about shares the logs`() {
        launch<AboutActivity>().use { scenario ->
            scenario.onActivity { activity ->
                // No logs yet
                activity.findViewById<android.view.View>(R.id.logsButton).performClick()
                assertEquals(context.getString(R.string.tankobon_no_logs), ShadowToast.getTextOfLatestToast())
                assertEquals(null, shadowOf(activity).nextStartedActivity)

                context.writeLog(LogInfo("import").apply { addEntry("A book") })
                context.writeLog(LogInfo("errors").apply { addEntry("An error") })
                activity.findViewById<android.view.View>(R.id.logsButton).performClick()
                val chooser = shadowOf(activity).nextStartedActivity
                assertEquals(Intent.ACTION_CHOOSER, chooser.action)
                @Suppress("DEPRECATION")
                val send = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
                assertEquals(Intent.ACTION_SEND_MULTIPLE, send.action)
                @Suppress("DEPRECATION")
                val uris = send.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)!!
                assertEquals(2, uris.size)
                assertTrue(uris.all { it.scheme == "content" })
                assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            }
        }
    }

    @Test
    fun `the LANraragi API key is never shown`() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        SecretStore.keyProvider = { key } // Robolectric has no Android Keystore
        SecretStore.clearCache()
        Settings.lrrApiKey = "super-secret-key"
        launch<SettingsActivity>().use { scenario ->
            scenario.onActivity { activity ->
                val fm = activity.supportFragmentManager
                val root = fm.fragments.filterIsInstance<SettingsFragment>().first()
                val screen = root.navigateToScreen(fm, "sources")
                fm.executePendingTransactions()
                settle()
                val pref = screen.findPreference<EditTextPreference>(Settings.Key.LRR_API_KEY)!!
                assertEquals(context.getString(R.string.tankobon_secret_set), pref.summary.toString())
                // The edit field gets the key from the encrypted store
                assertEquals("super-secret-key", pref.text)
                // What the edit dialog does on OK
                if (pref.callChangeListener("new-key")) pref.text = "new-key"
                assertEquals("new-key", Settings.lrrApiKey)
                assertFalse(
                    androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
                        .getString(Settings.Key.LRR_API_KEY, "")!!.contains("new-key")
                )
            }
        }
    }
}
