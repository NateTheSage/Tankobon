package me.devsaki.hentoid.ui

import android.content.Context
import android.net.Uri
import android.util.Base64
import me.devsaki.hentoid.database.CollectionDAO
import me.devsaki.hentoid.database.ObjectBoxDAO
import me.devsaki.hentoid.database.domains.Attribute
import me.devsaki.hentoid.database.domains.Chapter
import me.devsaki.hentoid.database.domains.Content
import me.devsaki.hentoid.database.domains.Group
import me.devsaki.hentoid.database.domains.GroupItem
import me.devsaki.hentoid.database.domains.ImageFile
import me.devsaki.hentoid.enums.AttributeType
import me.devsaki.hentoid.enums.Grouping
import me.devsaki.hentoid.enums.Site
import me.devsaki.hentoid.enums.StatusContent
import me.devsaki.hentoid.util.QueuePosition
import java.io.File

/**
 * Tankobon : a small library for the screen tests: downloaded books whose pages are real
 * (tiny) JPEG files in the app's private storage, a custom group, and a download queue
 */
class TestLibrary(private val context: Context) {
    val dao: CollectionDAO = ObjectBoxDAO()
    val books = mutableListOf<Content>()
    val queued = mutableListOf<Content>()
    var customGroup: Group? = null

    private val root = File(context.filesDir, "test-library").apply { mkdirs() }

    /** Fills the database, off the main thread (so that it isn't reported as a main-thread query) */
    fun build(nbBooks: Int = 4, nbQueued: Int = 2): TestLibrary {
        var error: Throwable? = null
        val worker = Thread {
            try {
                fill(nbBooks, nbQueued)
            } catch (t: Throwable) {
                error = t
            }
        }
        worker.start()
        worker.join()
        error?.let { throw it }
        return this
    }

    private fun fill(nbBooks: Int, nbQueued: Int) {
        for (i in 1..nbBooks) books.add(insertBook("Book $i", nbPages = 3 + i, withChapters = i == 1))
        for (i in 1..nbQueued) queued.add(insertQueued("Queued $i"))
        customGroup = insertCustomGroup("My group", books.take(2))
    }

    private fun attributes(i: String) = listOf(
        Attribute(type = AttributeType.ARTIST, name = "Artist $i"),
        Attribute(type = AttributeType.TAG, name = "tag$i"),
        Attribute(type = AttributeType.TAG, name = "common tag"),
        Attribute(type = AttributeType.LANGUAGE, name = "english")
    )

    fun insertBook(
        title: String,
        nbPages: Int = 4,
        withChapters: Boolean = false,
        site: Site = Site.NHENTAI,
        page: (Int) -> ByteArray = { JPEG },
        attributes: List<Attribute> = attributes(title.substringAfterLast(' '))
    ): Content {
        val folder = File(root, title.replace(' ', '_')).apply { mkdirs() }
        val c = Content(
            title = title, site = site, status = StatusContent.DOWNLOADED,
            dbUrl = "/g/${title.hashCode() and 0xFFFFF}/"
        )
        // The app stores SAF folder URIs; the pages themselves are readable files
        c.storageUri = treeUri(folder.name)
        val imgs = (1..nbPages).map {
            val file = File(folder, "%03d.jpg".format(it)).apply { writeBytes(page(it)) }
            ImageFile.fromImageUrl(it, "$IMAGE_HOST/$title/$it.jpg", StatusContent.DOWNLOADED, nbPages)
                .apply {
                    fileUri = Uri.fromFile(file).toString()
                    size = file.length()
                }
        }
        imgs.first().isCover = true
        c.setImageFiles(imgs)
        c.qtyPages = nbPages
        c.computeSize()
        c.addAttributes(attributes)
        if (withChapters) {
            val ch1 = Chapter(1, "https://example/ch/1", "Chapter 1", "ch1")
            val ch2 = Chapter(2, "https://example/ch/2", "Chapter 2", "ch2")
            c.setChapters(listOf(ch1, ch2))
            c.imageList.forEachIndexed { idx, img -> img.setChapter(if (idx < nbPages / 2) ch1 else ch2) }
        }
        c.id = dao.insertContent(c)
        return c
    }

    private fun insertQueued(title: String): Content {
        val c = Content(
            title = title, site = Site.NHENTAI, status = StatusContent.PAUSED,
            dbUrl = "/g/${title.hashCode() and 0xFFFFF}/"
        )
        val imgs = (1..3).map {
            ImageFile.fromImageUrl(it, "$IMAGE_HOST/$title/$it.jpg", StatusContent.SAVED, 3)
        }
        imgs.first().isCover = true
        c.setImageFiles(imgs)
        c.qtyPages = 3
        c.addAttributes(attributes(title.substringAfterLast(' ')))
        c.id = dao.insertContent(c)
        dao.addContentToQueue(c, null, null, QueuePosition.BOTTOM, false)
        return c
    }

    private fun insertCustomGroup(name: String, members: List<Content>): Group {
        val group = Group(grouping = Grouping.CUSTOM, name = name, subtype = 0)
        group.id = dao.insertGroup(group)
        members.forEachIndexed { idx, c -> dao.insertGroupItem(GroupItem(c, group, idx)) }
        return group
    }

    companion object {
        /** Nothing listens there: image downloads fail at once, without leaving the machine */
        const val IMAGE_HOST = "http://127.0.0.1:9"

        fun treeUri(folder: String): String =
            "content://com.android.externalstorage.documents/tree/primary%3ATankobonTest/document/primary%3ATankobonTest%2F$folder"

        /** A valid 1×1 JPEG */
        val JPEG: ByteArray = Base64.decode(
            "/9j/4AAQSkZJRgABAQEASABIAAD/2wBDAP//////////////////////////////////////////////" +
                    "////////////////////////////////////////wgALCAABAAEBAREA/8QAFBABAAAAAAAAAAAAAAAA" +
                    "AAAAAP/aAAgBAQABPxA=",
            Base64.DEFAULT
        )
    }
}
