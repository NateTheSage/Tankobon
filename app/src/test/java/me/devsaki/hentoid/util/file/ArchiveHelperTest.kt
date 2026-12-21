package me.devsaki.hentoid.util.file

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import me.zhanghai.android.libarchive.Archive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Tankobon : checks the libarchive backend of ArchiveHelper against small archives of each format
 *
 * libarchive is native code; the Android build of it can't load on the JVM running unit tests.
 * These tests run only when a host build of libarchive-jni is supplied with
 * -Ptankobon.libarchiveHostDir=<dir> (see docs/tankobon/archive-backend.md), and are skipped otherwise.
 *
 * The RAR samples come from libarchive's own test suite (BSD-2-Clause).
 */
@RunWith(RobolectricTestRunner::class)
class ArchiveHelperTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var context: Context

    @Before
    fun setUp() {
        val loaded = try {
            Archive.versionNumber() >= 3_008_000
        } catch (_: Throwable) {
            false
        }
        assumeTrue("No host build of libarchive-jni; skipping", loaded)
        context = ApplicationProvider.getApplicationContext()
    }

    private fun fixture(name: String): Uri {
        val target = tmp.newFile(name)
        javaClass.classLoader!!.getResourceAsStream("archives/$name")!!.use { input ->
            target.outputStream().use { input.copyTo(it) }
        }
        return target.toUri()
    }

    /** The helpers refuse to run on the main thread, which is the test thread here */
    private fun <T> offMain(block: () -> T): T {
        var result: Result<T>? = null
        val thread = Thread { result = runCatching(block) }
        thread.start()
        thread.join()
        return result!!.getOrThrow()
    }

    private fun extract(uri: Uri, entries: List<Triple<String, Long, String>>?): Map<Long, File> =
        extractAll(uri, entries).toMap()

    private fun extractAll(
        uri: Uri,
        entries: List<Triple<String, Long, String>>?
    ): List<Pair<Long, File>> {
        val out = tmp.newFolder()
        val extracted = ArrayList<Pair<Long, File>>()
        var completed = false
        offMain {
            context.extractArchiveEntries(
                uri, out, entries,
                onExtract = { id, fileUri -> extracted.add(Pair(id, File(fileUri.path!!))) },
                onComplete = { completed = true }
            )
        }
        assertTrue(completed)
        return extracted
    }

    @Test
    fun `7z entries are listed and extracted`() {
        val uri = fixture("plain.7z")
        val entries = offMain { context.getArchiveEntries(uri) }.filter { !it.isFolder }
        assertEquals(
            setOf("pages/01.jpg", "pages/02.jpg", "Cover.PNG"),
            entries.map { it.path }.toSet()
        )
        assertEquals(8L, entries.first { it.path == "pages/01.jpg" }.size)
        assertFalse(offMain { context.isArchiveEncrypted(uri) })

        // Selective extraction matches paths regardless of case, and renames
        val result = extract(
            uri, listOf(
                Triple("PAGES/02.JPG", 2L, "b.jpg"),
                Triple("cover.png", 7L, "cover.png")
            )
        )
        assertEquals(setOf(2L, 7L), result.keys)
        assertEquals("page two!", result[2L]!!.readText())
        assertEquals("b.jpg", result[2L]!!.name)
        assertEquals("cover", result[7L]!!.readText())
    }

    @Test
    fun `everything is extracted to a flat folder when no entry is given`() {
        val result = extractAll(fixture("plain.7z"), null)
        assertEquals(
            setOf("pages_01.jpg", "pages_02.jpg", "Cover.PNG"),
            result.map { it.second.name }.toSet()
        )
    }

    @Test
    fun `one entry can be extracted under several names`() {
        val result = extract(
            fixture("plain.zip"), listOf(
                Triple("pages/01.jpg", 1L, "first.jpg"),
                Triple("pages/01.jpg", 2L, "again.jpg")
            )
        )
        assertEquals("page one", result[1L]!!.readText())
        assertEquals("page one", result[2L]!!.readText())
    }

    @Test
    fun `zip entries listed by ZipReader can be extracted`() {
        val uri = fixture("plain.zip")
        val listed = offMain { context.getArchiveEntries(uri) }.filter { !it.isFolder }
        val result = extract(uri, listed.mapIndexed { i, e ->
            Triple(e.path, i.toLong(), "$i.bin")
        })
        assertEquals(listed.size, result.size)
        assertFalse(offMain { context.isArchiveEncrypted(uri) })
    }

    @Test
    fun `zip entries with undeclared Shift_JIS names still match`() {
        val uri = fixture("sjis.zip")
        val listed = offMain { context.getArchiveEntries(uri) }
        assertEquals(1, listed.size)
        val result = extract(uri, listOf(Triple(listed[0].path, 1L, "page.jpg")))
        assertTrue(result[1L]!!.readText().startsWith("sjis page"))
    }

    @Test
    fun `rar 4 and rar 5 are read`() {
        val rar4 = fixture("rar4.rar")
        val paths4 = offMain { context.getArchiveEntries(rar4) }.map { it.path }
        assertTrue(paths4.containsAll(listOf("test.txt", "testdir/test.txt")))
        assertEquals(
            "test text document\r\n",
            extract(rar4, listOf(Triple("testdir/test.txt", 1L, "t.txt")))[1L]!!.readText()
        )

        val rar5 = fixture("rar5.rar")
        assertEquals(listOf("helloworld.txt"), offMain { context.getArchiveEntries(rar5) }.map { it.path })
        assertEquals(
            "hello libarchive test suite!\n",
            extract(rar5, listOf(Triple("helloworld.txt", 1L, "h.txt")))[1L]!!.readText()
        )
        assertFalse(offMain { context.isArchiveEncrypted(rar5) })
    }

    @Test
    fun `encrypted archives are detected`() {
        assertTrue(offMain { context.isArchiveEncrypted(fixture("encrypted.zip")) })
        assertTrue(offMain { context.isArchiveEncrypted(fixture("encrypted_header.7z")) })
        assertTrue(offMain { context.isArchiveEncrypted(fixture("rar5_encrypted.rar")) })
    }

    @Test
    fun `an interrupted extraction stops`() {
        val uri = fixture("plain.7z")
        val out = tmp.newFolder()
        val error = runCatching {
            offMain {
                context.extractArchiveEntries(uri, out, null, interrupt = { true })
            }
        }.exceptionOrNull()
        assertTrue(error is java.io.IOException)
        assertEquals(0, out.listFiles()!!.size)
    }
}
