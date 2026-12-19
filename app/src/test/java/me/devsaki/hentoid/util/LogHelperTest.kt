package me.devsaki.hentoid.util

import android.content.Context
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import timber.log.Timber
import java.io.File

/**
 * Hendroid : logs stay in the app's private storage (security review #13)
 */
@RunWith(RobolectricTestRunner::class)
class LogHelperTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        // FileProvider caches its roots statically; Robolectric gives each test a new data folder
        FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
            .let { (it.get(null) as MutableMap<*, *>).clear() }
        Timber.plant(object : Timber.Tree() {
            override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
                println("$message ${t ?: ""}")
                t?.printStackTrace(System.out)
            }
        })
    }

    @After
    fun tearDown() = Timber.uprootAll()

    private fun log(name: String) = LogInfo(name).apply {
        setHeaderName(name)
        addEntry("Some title / some path")
    }

    @Test
    fun `log is written in private storage and shared through the FileProvider`() {
        val doc = context.writeLog(log("import"))
        assertNotNull(doc)
        assertEquals("content", doc!!.uri.scheme)
        assertTrue(doc.uri.authority!!.endsWith(".provider.FileProvider"))
        val file = File(context.logFolder(), "import_log.txt")
        assertTrue(file.exists())
        assertTrue(file.canonicalPath.startsWith(context.filesDir.canonicalPath))
        assertTrue(file.readText().contains("Some title / some path"))
        context.contentResolver.openInputStream(doc.uri)!!.use {
            assertTrue(it.readBytes().decodeToString().contains("Some title"))
        }
    }

    @Test
    fun `names can't leave the log folder`() {
        context.writeLog(log("../../escape"))
        assertTrue(context.listLogs().all { it.parentFile == context.logFolder() })
        assertTrue(context.listLogs().any { it.name.startsWith(".._.._escape") })
    }

    @Test
    fun `old logs are pruned`() {
        for (i in 0..(MAX_LOG_FILES + 5)) {
            context.writeLog(log("log$i"))
            File(context.logFolder(), "log${i}_log.txt").setLastModified(1_000_000L + i * 1000L)
        }
        assertTrue(context.listLogs().size <= MAX_LOG_FILES + 1)
        assertTrue(context.listLogs().none { it.name == "log0_log.txt" })
    }
}
