package me.devsaki.hentoid.dao

import me.devsaki.hentoid.database.CollectionDAO
import me.devsaki.hentoid.database.MainThreadQueryLogger
import me.devsaki.hentoid.database.ObjectBoxDAO
import me.devsaki.hentoid.mocks.AbstractObjectBoxTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Hendroid : debug builds report the call sites that query the database on the main thread
 */
@RunWith(RobolectricTestRunner::class)
class MainThreadQueryLoggerTest : AbstractObjectBoxTest() {

    private val dao: CollectionDAO = ObjectBoxDAO()

    override fun prepareData() {
        // No data needed
    }

    private fun reportedFromHere(method: String) =
        MainThreadQueryLogger.reported.keys.filter {
            it.contains(MainThreadQueryLoggerTest::class.java.name) && it.contains(method)
        }

    @Test
    fun `reports a query made on the main thread`() {
        mainQuery()
        val sites = reportedFromHere("mainQuery")
        assertEquals(sites.toString(), 1, sites.size)
        assertTrue(MainThreadQueryLogger.reported[sites[0]]!!.contains("SELECT", ignoreCase = true))
    }

    @Test
    fun `ignores a query made off the main thread`() {
        var error: Throwable? = null
        val thread = Thread {
            try {
                offMainQuery()
            } catch (t: Throwable) {
                error = t
            }
        }
        thread.start()
        thread.join()
        error?.let { throw it }
        assertTrue(reportedFromHere("offMainQuery").isEmpty())
    }

    private fun mainQuery() {
        dao.selectQueue()
    }

    private fun offMainQuery() {
        dao.selectQueue()
    }
}
