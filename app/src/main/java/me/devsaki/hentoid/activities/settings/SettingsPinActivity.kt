package me.devsaki.hentoid.activities.settings

import android.os.Bundle
import android.view.MenuItem
import me.devsaki.hentoid.activities.BaseActivity
import me.devsaki.hentoid.fragments.pin.LockSettingsFragment
import me.devsaki.hentoid.util.useLegacyInsets


class SettingsPinActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Same frame as the other settings screens: action bar, content kept clear of the system bars
        useLegacyInsets()
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .add(android.R.id.content, LockSettingsFragment())
                .commit()
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return if (item.itemId == android.R.id.home) {
            onBackPressedDispatcher.onBackPressed()
            true
        } else super.onOptionsItemSelected(item)
    }
}
