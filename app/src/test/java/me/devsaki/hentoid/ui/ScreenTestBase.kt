package me.devsaki.hentoid.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import me.devsaki.hentoid.core.AppStartup
import me.devsaki.hentoid.database.MainThreadQueryLogger
import me.devsaki.hentoid.database.ObjectBoxDB
import me.devsaki.hentoid.mocks.AbstractObjectBoxTest
import me.devsaki.hentoid.util.Settings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.robolectric.Shadows.shadowOf
import java.util.Collections

/**
 * Tankobon : base for the screen tests, which start the app's real activities on the JVM
 * (Robolectric) against an in-memory database.
 *
 * Each test fails if
 * - a thread dies with an uncaught exception (the app's own handler would restart the app and
 *   exit the process, which hides the failure)
 * - the database is queried on the main thread, unless the test expects it
 */
abstract class ScreenTestBase : AbstractObjectBoxTest() {
    protected val context: Context = ApplicationProvider.getApplicationContext()

    private val uncaught: MutableList<Throwable> = Collections.synchronizedList(mutableListOf())
    private var previousHandler: Thread.UncaughtExceptionHandler? = null
    private lateinit var reportedBefore: Set<String>

    /** Main-thread query sites this test tolerates (substring of the call site) */
    protected open val toleratedMainThreadSites: List<String> = emptyList()

    @Before
    fun setUpScreen() {
        // FileProvider caches its roots statically; Robolectric gives each test a new data folder
        androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            .apply { isAccessible = true }
            .let { (it.get(null) as MutableMap<*, *>).clear() }
        previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            System.err.println("Uncaught exception on ${t.name}")
            e.printStackTrace()
            uncaught.add(e)
        }
        // Background work is enqueued but never runs: the tests check the screens, not the workers
        try {
            WorkManager.initialize(context, Configuration.Builder().setExecutor { }.build())
        } catch (_: IllegalStateException) {
            // Already initialized by an earlier test of the same class
        }
        // As on a set-up device (the reader asks for it below Android 13)
        shadowOf(context as Application).grantPermissions(
            Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE
        )
        // A fresh database for every test: Robolectric gives each test a new data folder
        ObjectBoxDB.initInMemory(context)
        // What SplashActivity does; otherwise every screen restarts the app
        AppStartup.appKilled = false
        Settings.isFirstRunProcessComplete = true
        reportedBefore = MainThreadQueryLogger.reported.keys.toSet()
    }

    @After
    fun tearDownScreen() {
        Thread.setDefaultUncaughtExceptionHandler(previousHandler)
        if (uncaught.isNotEmpty()) {
            val first = uncaught.first()
            throw AssertionError("Uncaught exception during the test: $first", first)
        }
    }

    /** Main-thread query sites reported since the test started, minus the tolerated ones */
    protected fun newMainThreadQueries(): Map<String, String> =
        MainThreadQueryLogger.reported
            .filterKeys { it !in reportedBefore }
            .filterKeys { site -> toleratedMainThreadSites.none { site.contains(it) } }

    protected fun assertNoMainThreadQueries() {
        val found = newMainThreadQueries()
        if (found.isNotEmpty()) fail(
            "Database queried on the main thread:\n" +
                    found.entries.joinToString("\n") { "  ${it.key}\n      ${it.value.take(200)}" }
        )
    }

    /**
     * Run the main looper while background work (Dispatchers.IO, Room's LiveData) posts its
     * results: until [condition] holds, or without one until it has stayed idle for a while;
     * at most [timeoutMs]
     */
    protected fun settle(timeoutMs: Long = 3000, condition: (() -> Boolean)? = null) {
        val looper = shadowOf(Looper.getMainLooper())
        val end = System.currentTimeMillis() + timeoutMs
        var quietRounds = 0
        while (System.currentTimeMillis() < end) {
            looper.idle()
            if (condition?.invoke() == true) return
            Thread.sleep(50)
            if (looper.isIdle) quietRounds++ else quietRounds = 0
            if (condition == null && quietRounds >= 6) break
        }
        looper.idle()
    }

    protected inline fun <reified A : Activity> launch(intent: Intent? = null): ActivityScenario<A> {
        val scenario = if (intent != null) ActivityScenario.launch<A>(
            intent.setClass(context, A::class.java)
        ) else ActivityScenario.launch(A::class.java)
        settle()
        return scenario
    }

    /**
     * Start the screen, check it is shown and, if given, that [ready] becomes true (e.g. its
     * list shows the library); rotate it and check again; then close it
     */
    protected inline fun <reified A : Activity> assertScreenWorks(
        intent: Intent? = null,
        noinline ready: ((A) -> Boolean)? = null
    ) {
        val name = A::class.java.simpleName
        launch<A>(intent).use { scenario ->
            for (step in listOf("opened", "rotated")) {
                if (step == "rotated") {
                    scenario.recreate()
                    settle()
                }
                assertEquals("$name not shown once $step", Lifecycle.State.RESUMED, scenario.state)
                if (ready != null) {
                    val isReady = {
                        var result = false
                        scenario.onActivity { result = ready(it) }
                        result
                    }
                    // Generous: the wait ends as soon as the screen is ready, and a busy machine is slow
                    settle(15000, isReady)
                    assertTrue("$name not ready once $step", isReady())
                }
            }
        }
        settle()
        assertNoMainThreadQueries()
    }

    protected fun assertTrueEventually(message: String, timeoutMs: Long = 3000, condition: () -> Boolean) {
        settle(timeoutMs, condition)
        assertTrue(message, condition())
    }
}
