package me.devsaki.hentoid.util.file

import android.content.Context
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import com.itextpdf.io.image.ImageDataFactory
import com.itextpdf.kernel.geom.PageSize
import com.itextpdf.kernel.pdf.EncryptionConstants
import com.itextpdf.kernel.pdf.PdfDocument
import com.itextpdf.kernel.pdf.PdfWriter
import com.itextpdf.kernel.pdf.WriterProperties
import com.itextpdf.layout.Document
import com.itextpdf.layout.element.Image
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

/**
 * Hendroid : reading PDFs with iText 9, including an AES-256 encrypted one
 * (which goes through the Bouncy Castle adapter)
 */
@RunWith(RobolectricTestRunner::class)
class PdfManagerTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var context: Context

    @Before
    fun setUp() {
        System.setProperty("java.awt.headless", "true")
        context = ApplicationProvider.getApplicationContext()
    }

    private fun jpeg(width: Int, height: Int, rgb: Int): ByteArray {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        for (x in 0 until width) for (y in 0 until height) img.setRGB(x, y, rgb)
        return ByteArrayOutputStream().also { ImageIO.write(img, "jpg", it) }.toByteArray()
    }

    private fun writePdf(file: File, pages: List<ByteArray>, props: WriterProperties) {
        PdfDocument(PdfWriter(file.absolutePath, props)).use { pdf ->
            Document(pdf, PageSize.A4).use { doc ->
                pages.forEachIndexed { index, data ->
                    val image = Image(ImageDataFactory.create(data))
                    pdf.addNewPage(PageSize(image.imageWidth, image.imageHeight))
                    image.setFixedPosition(index + 1, 0f, 0f)
                    doc.add(image)
                }
            }
        }
    }

    private fun check(props: WriterProperties) {
        val pages = listOf(jpeg(40, 30, 0xFF0000), jpeg(20, 50, 0x00FF00))
        val file = tmp.newFile("test.pdf")
        writePdf(file, pages, props)

        val entries = PdfManager().getEntries(context, file.toUri())
        // Page.index.extension; the extension comes from MimeTypeMap (jpg on Android, jpeg here)
        assertEquals(listOf("1.0", "2.0"), entries.map { it.path.substringBeforeLast('.') })
        assertTrue(entries.all { it.path.endsWith(".jpg") || it.path.endsWith(".jpeg") })
        // JPEGs are extracted as stored, byte for byte
        assertEquals(pages.map { it.size.toLong() }, entries.map { it.size })

        val first = PdfManager().getEntries(context, file.toUri(), stopFirst = true)
        assertEquals(1, first.size)
    }

    @Test
    fun readsPlainPdf() {
        check(WriterProperties())
    }

    @Test
    fun readsAesEncryptedPdf() {
        // Owner password only: opens without a password, like most "protected" PDFs
        val props = WriterProperties().setStandardEncryption(
            null,
            "owner".toByteArray(),
            EncryptionConstants.ALLOW_PRINTING,
            EncryptionConstants.ENCRYPTION_AES_256
        )
        check(props)
        assertTrue(File(tmp.root, "test.pdf").readBytes().decodeToString().contains("/Encrypt"))
    }
}
