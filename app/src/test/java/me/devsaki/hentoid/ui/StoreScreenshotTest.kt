package me.devsaki.hentoid.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.view.View
import androidx.fragment.app.DialogFragment
import androidx.recyclerview.widget.RecyclerView
import me.devsaki.hentoid.R
import me.devsaki.hentoid.activities.LibraryActivity
import me.devsaki.hentoid.activities.ReaderActivity
import me.devsaki.hentoid.activities.UnlockActivity
import me.devsaki.hentoid.activities.bundles.ReaderActivityBundle
import me.devsaki.hentoid.activities.settings.SettingsActivity
import me.devsaki.hentoid.database.domains.Attribute
import me.devsaki.hentoid.enums.AttributeType
import me.devsaki.hentoid.enums.Site
import me.devsaki.hentoid.util.PinHelper
import me.devsaki.hentoid.util.Settings
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.Shadows.shadowOf
import java.awt.BasicStroke
import java.awt.Font
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Rectangle2D
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import java.io.File

/**
 * Tankobon : the store screenshots (fastlane/metadata/android/en-US/images/phoneScreenshots).
 * The library is made up: titles, artists and pictures are drawn here, so the pictures hold
 * nothing explicit and nobody else's work. The books are local imports (Site.NONE), so the
 * app's own icon stands where a site's would.
 *
 *   ./gradlew :app:testDebugUnitTest --tests '*StoreScreenshotTest*' -Ptankobon.storeScreenshots=true
 *
 * The pictures go to app/build/store-screenshots; look at them before copying them over.
 * Robolectric draws no status or navigation bar.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class StoreScreenshotTest : ScreenTestBase() {

    private class Book(val title: String, val artist: String, val tag: String, val top: Int, val bottom: Int)

    private val books = listOf(
        Book("Lantern Season", "Mika Aono", "slice of life", 0xFF470047.toInt(), 0xFFE07A5F.toInt()),
        Book("The Paper Crane Café", "Ren Takeda", "comedy", 0xFF1D3557.toInt(), 0xFF8ECAE6.toInt()),
        Book("Tidewater", "Sora Ichikawa", "drama", 0xFF023E3A.toInt(), 0xFF52B788.toInt()),
        Book("Afterschool Astronomy", "Yui Kanda", "school life", 0xFF10002B.toInt(), 0xFF7B2CBF.toInt()),
        Book("Small Hours", "Haru Mizuno", "romance", 0xFF5F0F40.toInt(), 0xFFFB8B24.toInt()),
        Book("Kiriyama in Summer", "Aki Sato", "slice of life", 0xFF283618.toInt(), 0xFFDDA15E.toInt()),
        Book("Ninth Platform", "Tomo Hayashi", "mystery", 0xFF22223B.toInt(), 0xFF9A8C98.toInt()),
        Book("Snowfall Letters", "Nao Fujii", "romance", 0xFF14213D.toInt(), 0xFFE5E5E5.toInt()),
    )

    private lateinit var library: TestLibrary

    @Before
    fun setUpLibrary() {
        assumeTrue(System.getProperty("tankobon.storeScreenshots") == "true")
        // As on a set-up phone: otherwise the library shows a "notifications are disabled" banner
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        // Start Robolectric's native graphics on this thread, before the app decodes covers on
        // its own threads: two threads starting it at once abort the test JVM
        val warmUp = cover(books[0])
        BitmapFactory.decodeByteArray(warmUp, 0, warmUp.size)
            .copyPixelsToBuffer(java.nio.ByteBuffer.allocate(4 * 700 * 1000))
        Canvas(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)).drawColor(0)
        library = TestLibrary(context)
        val pictures = books.associateWith { b -> (1..6).map { if (it == 1) cover(b) else page(b, it) } }
        val worker = Thread {
            books.forEach { b ->
                library.books.add(
                    library.insertBook(
                        b.title, nbPages = 6, site = Site.NONE,
                        page = { pictures.getValue(b)[it - 1] },
                        attributes = listOf(
                            Attribute(type = AttributeType.ARTIST, name = b.artist),
                            Attribute(type = AttributeType.TAG, name = b.tag),
                            Attribute(type = AttributeType.LANGUAGE, name = "english")
                        )
                    )
                )
            }
        }
        worker.start()
        worker.join()
    }

    private fun shot(name: String, activity: Activity) {
        settle(5000)
        if (activity is LibraryActivity) activity.findViewById<RecyclerView>(R.id.recycler_view)?.scrollToPosition(0)
        // The test library's folders are made-up SAF URIs, so the reader offers to download the
        // book again; on a phone the folder is there and the button isn't shown
        activity.findViewById<View>(R.id.viewer_redownload_btn)?.visibility = View.GONE
        settle(2000)
        val view = activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val folder = File("build/store-screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream()
            .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun library1Grid() {
        Settings.libraryDisplay = Settings.Value.LIBRARY_DISPLAY_GRID
        launch<LibraryActivity>().use { s -> s.onActivity { shot("1_library_grid", it) } }
    }

    @Test
    fun library2List() {
        Settings.libraryDisplay = Settings.Value.LIBRARY_DISPLAY_LIST
        launch<LibraryActivity>().use { s -> s.onActivity { shot("2_library_list", it) } }
    }

    @Test
    fun reader3() {
        // A book of panel pages only, so that the reader opens on one (not on a cover)
        val b = books[0]
        val pages = (2..5).map { page(b, it) }
        var id = 0L
        Thread {
            id = library.insertBook("${b.title}, chapter 2", nbPages = pages.size, site = Site.NONE,
                page = { pages[it - 1] }).id
        }.apply { start(); join() }
        val intent = Intent().putExtras(ReaderActivityBundle().apply { contentId = id }.bundle)
        launch<ReaderActivity>(intent).use { s -> s.onActivity { shot("3_reader", it) } }
    }

    @Test
    fun settings4() {
        launch<SettingsActivity>().use { s -> s.onActivity { shot("4_settings", it) } }
    }

    @Test
    fun appLock5() {
        PinHelper.setPin("1234")
        Settings.lockType = 1
        launch<UnlockActivity>().use { s ->
            s.onActivity { activity ->
                settle(3000)
                val dialog = activity.supportFragmentManager.fragments
                    .filterIsInstance<DialogFragment>().first().requireDialog()
                // The PIN pad is a dialog, in its own window: draw it over the activity
                val view = activity.window.decorView
                val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                view.draw(canvas)
                val dv = dialog.window!!.decorView
                canvas.translate((view.width - dv.width) / 2f, (view.height - dv.height) / 2f)
                dv.draw(canvas)
                val folder = File("build/store-screenshots").apply { mkdirs() }
                File(folder, "5_app_lock.png").outputStream()
                    .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    // --- Pictures, drawn with AWT (plain Java)

    private fun argb(c: Int) = java.awt.Color(c, true)

    private fun jpeg(img: BufferedImage): ByteArray =
        ByteArrayOutputStream().also { ImageIO.write(img, "jpg", it) }.toByteArray()

    private fun canvas(w: Int, h: Int): Pair<BufferedImage, Graphics2D> {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        return img to g
    }

    private fun cover(b: Book): ByteArray {
        val w = 700
        val h = 1000
        val (img, g) = canvas(w, h)
        g.paint = GradientPaint(0f, 0f, argb(b.top), 0f, h.toFloat(), argb(b.bottom))
        g.fillRect(0, 0, w, h)
        // A moon, hills and a few stars
        g.color = java.awt.Color(255, 244, 214, 220)
        g.fill(Ellipse2D.Float(w * 0.72f - 90, h * 0.30f - 90, 180f, 180f))
        g.color = java.awt.Color.WHITE
        for (i in 0 until 14) g.fill(Ellipse2D.Float((i * 97 % w) - 4f, (60 + i * 53 % 360) - 4f, 8f, 8f))
        g.color = java.awt.Color(0, 0, 0, 150)
        g.fill(Ellipse2D.Float(-200f, h * 0.70f, w * 0.75f + 200, h * 0.6f))
        g.color = java.awt.Color(0, 0, 0, 200)
        g.fill(Ellipse2D.Float(w * 0.3f, h * 0.78f, w * 0.7f + 250, h * 0.62f))
        // Title and artist
        g.color = java.awt.Color.WHITE
        g.font = Font(Font.SERIF, Font.BOLD, 76)
        var y = 170
        wrap(b.title, g, w - 100).forEach { g.drawString(it, 50, y); y += 88 }
        g.font = Font(Font.SANS_SERIF, Font.PLAIN, 36)
        g.drawString(b.artist, 50, y + 10)
        g.dispose()
        return jpeg(img)
    }

    /** A page of panels: skies, horizons and speech bubbles */
    private fun page(b: Book, n: Int): ByteArray {
        val (img, g) = canvas(900, 1300)
        g.color = java.awt.Color.WHITE
        g.fillRect(0, 0, 900, 1300)
        g.stroke = BasicStroke(6f)
        val panels = listOf(
            Rectangle2D.Float(40f, 40f, 820f, 420f),
            Rectangle2D.Float(40f, 490f, 400f, 370f), Rectangle2D.Float(470f, 490f, 390f, 370f),
            Rectangle2D.Float(40f, 890f, 820f, 370f)
        )
        panels.forEachIndexed { i, r ->
            g.paint = GradientPaint(0f, r.y, argb(b.bottom), 0f, r.y + r.height, java.awt.Color.WHITE)
            g.fill(r)
            g.color = java.awt.Color(40, 40, 40)
            val horizon = r.y + r.height * (0.55f + 0.1f * ((i + n) % 3))
            g.fill(Rectangle2D.Float(r.x, horizon, r.width, r.y + r.height - horizon))
            g.color = java.awt.Color(255, 250, 235, 230)
            val rad = r.height * 0.12f
            g.fill(Ellipse2D.Float(r.x + r.width * (0.2f + 0.2f * ((i + n) % 4)) - rad, r.y + r.height * 0.3f - rad, 2 * rad, 2 * rad))
            if ((i + n) % 2 == 0) {
                // A speech bubble with a few lines of "text"
                val bubble = Ellipse2D.Float(r.x + r.width * 0.5f, r.y + 25f, r.width * 0.5f - 25f, r.height * 0.4f - 25f)
                g.color = java.awt.Color.WHITE
                g.fill(bubble)
                g.color = java.awt.Color.BLACK
                g.draw(bubble)
                g.color = java.awt.Color(90, 90, 90)
                for (k in 0..2) {
                    val ly = bubble.y + bubble.height * (0.35f + k * 0.15f)
                    g.fill(Rectangle2D.Float(bubble.x + bubble.width * 0.25f, ly, bubble.width * (0.5f - 0.1f * k), 8f))
                }
            }
            g.color = java.awt.Color.BLACK
            g.draw(r)
        }
        g.dispose()
        return jpeg(img)
    }

    private fun wrap(text: String, g: Graphics2D, width: Int): List<String> {
        val fm = g.fontMetrics
        val lines = mutableListOf<String>()
        var current = ""
        text.split(' ').forEach { word ->
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (fm.stringWidth(candidate) <= width) current = candidate
            else {
                lines.add(current); current = word
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines
    }
}
