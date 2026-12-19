package me.devsaki.hentoid.ui

import android.app.Activity
import android.content.Intent
import androidx.recyclerview.widget.RecyclerView
import me.devsaki.hentoid.R
import me.devsaki.hentoid.activities.AboutActivity
import me.devsaki.hentoid.activities.DuplicateDetectorActivity
import me.devsaki.hentoid.activities.IntroActivity
import me.devsaki.hentoid.activities.LibraryActivity
import me.devsaki.hentoid.activities.MetadataEditActivity
import me.devsaki.hentoid.activities.QueueActivity
import me.devsaki.hentoid.activities.ReaderActivity
import me.devsaki.hentoid.activities.RenamingRulesActivity
import me.devsaki.hentoid.activities.SearchActivity
import me.devsaki.hentoid.activities.ToolsActivity
import me.devsaki.hentoid.activities.TransformActivity
import me.devsaki.hentoid.activities.bundles.MetaEditActivityBundle
import me.devsaki.hentoid.activities.bundles.ReaderActivityBundle
import me.devsaki.hentoid.activities.bundles.TransformActivityBundle
import me.devsaki.hentoid.activities.settings.SettingsActivity
import me.devsaki.hentoid.activities.settings.SettingsKeybindActivity
import me.devsaki.hentoid.activities.settings.SettingsPinActivity
import me.devsaki.hentoid.activities.settings.SettingsSourceSpecificsActivity
import me.devsaki.hentoid.activities.settings.SettingsStorageActivity
import me.devsaki.hentoid.activities.bundles.SettingsSourceSpecificsBundle
import me.devsaki.hentoid.enums.Site
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Hendroid : every screen opens with a small library, survives a configuration change, and
 * doesn't query the database on the main thread
 */
@RunWith(RobolectricTestRunner::class)
open class ScreensSmokeTest : ScreenTestBase() {
    private lateinit var library: TestLibrary

    @Before
    fun setUpLibrary() {
        library = TestLibrary(context).build()
    }

    @Test
    fun library() = assertScreenWorks<LibraryActivity> {
        it.listCount(R.id.recycler_view) == library.books.size
    }

    @Test
    fun queue() = assertScreenWorks<QueueActivity> {
        it.listCount(R.id.queue_list) == library.queued.size
    }

    @Test
    fun reader() = assertScreenWorks<ReaderActivity>(
        Intent().putExtras(ReaderActivityBundle().apply { contentId = library.books[0].id }.bundle)
    ) { it.listCount(R.id.recycler_view) == library.books[0].qtyPages }

    @Test
    fun metadataEdit() = assertScreenWorks<MetadataEditActivity>(
        Intent().putExtras(MetaEditActivityBundle().apply {
            contentIds = longArrayOf(library.books[0].id, library.books[1].id)
        }.bundle)
    )

    @Test
    fun transform() = assertScreenWorks<TransformActivity>(
        Intent().putExtras(TransformActivityBundle().apply {
            contentIds = longArrayOf(library.books[0].id)
        }.bundle)
    )

    @Test
    fun search() = assertScreenWorks<SearchActivity>()

    @Test
    fun settings() = assertScreenWorks<SettingsActivity>()

    @Test
    fun settingsStorage() = assertScreenWorks<SettingsStorageActivity>()

    @Test
    fun settingsPin() = assertScreenWorks<SettingsPinActivity>()

    @Test
    fun settingsKeybind() = assertScreenWorks<SettingsKeybindActivity>()

    @Test
    fun settingsSourceSpecifics() = assertScreenWorks<SettingsSourceSpecificsActivity>(
        Intent().putExtras(SettingsSourceSpecificsBundle().apply { site = Site.NHENTAI.code }.bundle)
    )

    @Test
    fun tools() = assertScreenWorks<ToolsActivity>()

    @Test
    fun about() = assertScreenWorks<AboutActivity>()

    @Test
    fun duplicateDetector() = assertScreenWorks<DuplicateDetectorActivity>()

    @Test
    fun renamingRules() = assertScreenWorks<RenamingRulesActivity>()

    @Test
    fun intro() = assertScreenWorks<IntroActivity>()

    private fun Activity.listCount(id: Int): Int =
        findViewById<RecyclerView>(id)?.adapter?.itemCount ?: -1
}
