package me.devsaki.hentoid.dao

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import me.devsaki.hentoid.activities.bundles.SearchActivityBundle.Companion.buildSearchUri
import me.devsaki.hentoid.database.CollectionDAO
import me.devsaki.hentoid.database.ObjectBoxDAO
import me.devsaki.hentoid.database.ObjectBoxDB
import me.devsaki.hentoid.database.domains.Attribute
import me.devsaki.hentoid.database.domains.Chapter
import me.devsaki.hentoid.database.domains.Content
import me.devsaki.hentoid.database.domains.Group
import me.devsaki.hentoid.database.domains.GroupItem
import me.devsaki.hentoid.database.domains.ImageFile
import me.devsaki.hentoid.database.domains.SiteBookmark
import me.devsaki.hentoid.enums.AttributeType
import me.devsaki.hentoid.enums.Grouping
import me.devsaki.hentoid.enums.Site
import me.devsaki.hentoid.enums.StatusContent
import me.devsaki.hentoid.mocks.AbstractObjectBoxTest
import me.devsaki.hentoid.util.QueuePosition
import me.devsaki.hentoid.util.Settings
import me.devsaki.hentoid.widget.ContentSearchManager.ContentSearchBundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Exercises the Room implementation of the collection database through the DAO,
 * on an in-memory database
 */
@RunWith(RobolectricTestRunner::class)
class RoomDatabaseTest : AbstractObjectBoxTest() {

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private val dao: CollectionDAO = ObjectBoxDAO()

    override fun prepareData() {
        // Each test creates its own data; the database is shared by the class
    }

    private fun newBook(
        title: String,
        site: Site = Site.NHENTAI,
        status: StatusContent = StatusContent.DOWNLOADED,
        nbPages: Int = 3,
        attrs: List<Attribute> = emptyList(),
        url: String = "/$title"
    ): Content {
        val c = Content(title = title, site = site, status = status, dbUrl = url)
        val imgs = (1..nbPages).map {
            ImageFile.fromImageUrl(it, "http://img/$title/$it.jpg", StatusContent.DOWNLOADED, nbPages)
                .apply { size = 100L * it }
        }
        imgs.firstOrNull()?.isCover = true
        c.setImageFiles(imgs)
        c.qtyPages = nbPages
        c.computeSize()
        c.addAttributes(attrs)
        return c
    }

    private fun bundle(block: ContentSearchBundle.() -> Unit = {}): ContentSearchBundle {
        val result = ContentSearchBundle()
        result.sortField = Settings.Value.ORDER_FIELD_TITLE
        result.sortDesc = false
        result.block()
        return result
    }

    private fun <T> LiveData<T>.awaitValue(predicate: (T) -> Boolean = { true }): T {
        var data: T? = null
        val latch = CountDownLatch(1)
        val observer = Observer<T> {
            if (predicate(it)) {
                data = it
                latch.countDown()
            }
        }
        observeForever(observer)
        try {
            assertTrue("LiveData value never came", latch.await(5, TimeUnit.SECONDS))
        } finally {
            removeObserver(observer)
        }
        @Suppress("UNCHECKED_CAST")
        return data as T
    }

    @Test
    fun `insert and read back a book with its relations`() {
        val content = newBook(
            "Relations",
            attrs = listOf(
                Attribute(type = AttributeType.ARTIST, name = "Some Artist"),
                Attribute(type = AttributeType.TAG, name = "sometag")
            )
        )
        val chapter1 = Chapter(1, "http://ch/1", "Chapter 1", "ch1")
        val chapter2 = Chapter(2, "http://ch/2", "Chapter 2", "ch2")
        content.setChapters(listOf(chapter1, chapter2))
        content.imageList.forEachIndexed { idx, img ->
            img.setChapter(if (idx < 2) chapter1 else chapter2)
        }
        val id = dao.insertContent(content)
        assertTrue(id > 0)

        val read = dao.selectContent(id)
        assertNotNull(read)
        read!!
        assertEquals("Relations", read.title)
        assertEquals(StatusContent.DOWNLOADED, read.status)
        assertEquals(Site.NHENTAI, read.site)
        assertEquals(600L, read.size)

        // Backlinks
        val imgs = read.imageList
        assertEquals(3, imgs.size)
        assertEquals(listOf(1, 2, 3), imgs.map { it.order })
        assertTrue(imgs.all { it.content.targetId == id })
        assertTrue(imgs[0].isCover)
        assertEquals(id, imgs[0].content.target.id)

        val chapters = dao.selectChapters(id)
        assertEquals(2, chapters.size)
        assertEquals(2, chapters[0].imageList.size)
        assertEquals(1, chapters[1].imageList.size)
        assertEquals("Chapter 2", imgs[2].linkedChapter?.name)

        // Many-to-many; names of new attributes are normalized
        val attrs = read.attributeList
        assertEquals(setOf("some artist", "sometag"), attrs.map { it.name }.toSet())
        val artist = attrs.first { it.type == AttributeType.ARTIST }
        assertEquals(listOf(id), artist.contents.map { it.id })
    }

    @Test
    fun `existing attributes are reused and replaced attributes unlinked`() {
        val id1 = dao.insertContent(
            newBook("Reuse1", attrs = listOf(Attribute(type = AttributeType.TAG, name = "shared")))
        )
        val id2 = dao.insertContent(
            newBook("Reuse2", attrs = listOf(Attribute(type = AttributeType.TAG, name = "SHARED")))
        )
        val shared1 = dao.selectContent(id1)!!.attributeList.single()
        val shared2 = dao.selectContent(id2)!!.attributeList.single()
        assertEquals(shared1.id, shared2.id)
        assertEquals(setOf(id1, id2), shared1.contents.map { it.id }.toSet())

        // Replace the attributes of the 2nd book
        val c2 = dao.selectContent(id2)!!
        c2.putAttributes(listOf(Attribute(type = AttributeType.TAG, name = "other")))
        dao.insertContent(c2)
        assertEquals(listOf("other"), dao.selectContent(id2)!!.attributeList.map { it.name })
        assertEquals(listOf(id1), dao.selectAttribute(shared1.id)!!.contents.map { it.id })

        // Orphan cleanup
        val c1 = dao.selectContent(id1)!!
        c1.clearAttributes()
        dao.insertContent(c1)
        dao.cleanupOrphanAttributes()
        assertNull(dao.selectAttribute(shared1.id))
    }

    @Test
    fun `delete a book and everything attached to it`() {
        val id = dao.insertContent(
            newBook("ToDelete", attrs = listOf(Attribute(type = AttributeType.TAG, name = "deltag")))
        )
        val content = dao.selectContent(id)!!
        val imgIds = content.imageList.map { it.id }
        val group = Group(Grouping.ARTIST, "deleteme", 0)
        dao.insertGroup(group)
        dao.insertGroupItem(GroupItem(content, group, -1))
        assertEquals(1, dao.selectGroupItems(id, Grouping.ARTIST).size)

        dao.deleteContent(content)
        assertNull(dao.selectContent(id))
        assertTrue(dao.selectImageFiles(imgIds.toLongArray()).isEmpty())
        assertTrue(dao.selectChapters(id).isEmpty())
        assertTrue(dao.selectGroupItems(id, Grouping.ARTIST).isEmpty())
        // Non-custom group with a single item is deleted with it
        assertNull(dao.selectGroup(group.id))
    }

    @Test
    fun `replace the image list of a book`() {
        val id = dao.insertContent(newBook("Replace", nbPages = 4))
        val newImgs = (1..2).map {
            ImageFile.fromImageUrl(it, "http://new/$it.jpg", StatusContent.SAVED, 2)
        }
        dao.replaceImageList(id, newImgs)
        val imgs = dao.selectImagesFromContent(id, false)
        assertEquals(listOf("http://new/1.jpg", "http://new/2.jpg"), imgs.map { it.url })
        dao.updateImageContentStatus(id, StatusContent.SAVED, StatusContent.DOWNLOADED)
        assertTrue(dao.selectImagesFromContent(id, true).size == 2)
    }

    @Test
    fun `queue operations`() {
        val c1 = newBook("Queued1", status = StatusContent.SAVED, url = "/q1")
        val c2 = newBook("Queued2", status = StatusContent.SAVED, url = "/q2")
        dao.insertContent(c1)
        dao.insertContent(c2)
        dao.addContentToQueue(c1, null, null, QueuePosition.BOTTOM, false)
        dao.addContentToQueue(c2, null, null, QueuePosition.TOP, false)

        val queue = dao.selectQueue()
        assertEquals(listOf(c2.id, c1.id), queue.map { it.content.targetId })
        assertEquals(listOf(1, 2), queue.map { it.rank })
        assertEquals("Queued2", queue[0].linkedContent?.title)
        assertEquals(StatusContent.PAUSED, dao.selectContent(c1.id)!!.status)
        assertEquals(setOf("/q1", "/q2"), dao.selectQueueUrls(Site.NHENTAI))
        assertEquals(2L, dao.countAllQueueBooks())

        dao.deleteQueue(c2)
        assertEquals(listOf(c1.id), dao.selectQueue().map { it.content.targetId })
        assertEquals(setOf("/q1"), dao.selectQueueUrls(Site.NHENTAI))
    }

    @Test
    fun `search books`() {
        val artist = Attribute(type = AttributeType.ARTIST, name = "searchartist")
        val b1 = dao.insertContent(newBook("Bravo search", attrs = listOf(artist)))
        val b2 = dao.insertContent(newBook("alpha SEARCH", site = Site.HITOMI))
        val b3 = dao.insertContent(newBook("Charlie other", site = Site.HITOMI))
        val inQueue =
            dao.insertContent(newBook("Delta search", status = StatusContent.SAVED, url = "/d"))
        val all = setOf(b1, b2, b3)

        // Full-text on title, case-insensitive, sorted by title (case-insensitive)
        val byTitle = dao.searchStoredContentIds(bundle { query = "search" })
        assertEquals(listOf(b2, b1), byTitle)
        assertFalse(byTitle.contains(inQueue))
        assertEquals(
            listOf(b1, b2),
            dao.searchStoredContentIds(bundle { query = "search"; sortDesc = true })
        )

        // Full-text on attribute names
        assertEquals(listOf(b1), dao.searchStoredContentIds(bundle { query = "searchart" }))

        // Attribute filter
        val dbArtist = dao.selectContent(b1)!!.attributeList.single()
        val byAttr = dao.searchStoredContentIds(bundle {
            attributes = buildSearchUri(setOf(dbArtist)).toString()
        })
        assertEquals(listOf(b1), byAttr)

        // Source filter, with the source attribute as the UI gets it
        val hitomi = ObjectBoxDB.selectAvailableSources()
            .single { it.name.equals(Site.HITOMI.description, true) }
        assertEquals(Site.HITOMI.code.toLong(), hitomi.id)
        val bySite = dao.searchStoredContentIds(bundle {
            attributes = buildSearchUri(setOf(hitomi)).toString()
        })
        assertTrue(bySite.containsAll(listOf(b2, b3)))
        assertFalse(bySite.contains(b1))

        // Favourites
        val fav = dao.selectContent(b3)!!
        fav.favourite = true
        dao.insertContentCore(fav)
        assertEquals(listOf(b3), dao.searchStoredContentIds(bundle {
            filterBookFavourites = true
            query = "charlie"
        }))


        // Unfiltered search contains everything from the library
        assertTrue(dao.searchStoredContentIds(bundle()).containsAll(all))
    }

    @Test
    fun `memory usage per source`() {
        dao.insertContent(newBook("Mem1", site = Site.PURURIN, nbPages = 2))
        dao.insertContent(newBook("Mem2", site = Site.PURURIN, nbPages = 1))
        val usage = dao.selectPrimaryMemoryUsagePerSource()
        val pururin = usage[Site.PURURIN]
        assertNotNull(pururin)
        assertEquals(2, pururin!!.first)
        assertEquals(400L, pururin.second) // (100 + 200) + 100
    }

    @Test
    fun `custom groups and covers`() {
        val c1 = dao.selectContent(dao.insertContent(newBook("Grouped1", url = "/g1")))!!
        val c2 = dao.selectContent(dao.insertContent(newBook("Grouped2", url = "/g2")))!!
        val group = Group(Grouping.CUSTOM, "My group", -1)
        val groupId = dao.insertGroup(group)
        assertTrue(groupId > 0)

        val item1 = GroupItem(c1, group, -1)
        dao.insertGroupItem(item1)
        dao.insertGroupItem(GroupItem(c2, group, -1))

        val dbGroup = dao.selectGroup(groupId)!!
        assertEquals(c1.id, dbGroup.coverContent.targetId)
        assertEquals(listOf(c1.id, c2.id), dbGroup.contentIds)
        // Auto-numbering starts at 1, as with ObjectBox
        assertEquals(listOf(1, 2), dbGroup.getItems().map { it.order })
        assertTrue(dao.selectGroups(Grouping.CUSTOM.id).any { it.id == groupId })

        // Same behaviour as upstream with ObjectBox : deleteGroupItems only clears the cover when
        // the group's cover relation has already been resolved, which isn't the case for a group
        // freshly loaded from the database, so the cover stays
        // TODO fix upstream ; kept as is to keep the migration behaviour-neutral
        dao.deleteGroupItems(listOf(item1.id))
        assertEquals(c1.id, dao.selectGroup(groupId)!!.coverContent.targetId)
        assertEquals(listOf(c2.id), dao.selectGroup(groupId)!!.contentIds)
    }

    @Test
    fun `new to-one targets are stored with their owner`() {
        val content = newBook("Cascade", url = "/cascade")
        val group = Group(Grouping.CUSTOM, "Cascade group", 0)
        val item = GroupItem(content, group, 0)
        ObjectBoxDB.insertGroupItem(item)
        assertTrue(content.id > 0)
        assertTrue(group.id > 0)
        assertEquals(content.id, dao.selectGroupItems(content.id, Grouping.CUSTOM).single().contentId)
        assertEquals(3, dao.selectContent(content.id)!!.imageList.size)
    }

    @Test
    fun `duplicate bookmarks`() {
        dao.insertBookmark(SiteBookmark(site = Site.TSUMINO, title = "a", url = "http://dupe/a"))
        dao.insertBookmark(SiteBookmark(site = Site.TSUMINO, title = "b", url = "http://dupe/a/"))
        dao.insertBookmark(SiteBookmark(site = Site.TSUMINO, title = "c", url = "http://dupe/c"))
        val dupes = ObjectBoxDB.selectAllDuplicateBookmarksQ().find()
        assertEquals(listOf("http://dupe/a/"), dupes.map { it.url })
        assertEquals(listOf(1, 2, 3), dao.selectBookmarks(Site.TSUMINO).map { it.order })
    }

    @Test
    fun `live data follows changes`() {
        val live = dao.countAllBooksLive()
        val before = live.awaitValue()
        dao.insertContent(newBook("Live1", url = "/live1"))
        val after = live.awaitValue { it == before + 1 }
        assertEquals(before + 1, after)
    }

    @Test
    fun `paged search`() {
        repeat(30) { dao.insertContent(newBook("Paged %02d".format(it), url = "/paged$it")) }
        val paged = dao.searchStoredContent(bundle { query = "paged"; loadAll = true })
            .awaitValue { it.size == 30 }
        assertEquals("Paged 00", paged[0]?.title)
        assertEquals("Paged 29", paged[29]?.title)
    }

    @Test
    fun `stream stored content`() {
        val ids = (1..12).map { dao.insertContent(newBook("Stream$it", url = "/stream$it")) }
        val seen = ArrayList<Long>()
        dao.streamStoredContent(false, emptySet(), -1, false) { seen.add(it.id) }
        assertTrue(seen.containsAll(ids))
        assertEquals(seen.size.toLong(), dao.countStoredContent(false))
    }
}
