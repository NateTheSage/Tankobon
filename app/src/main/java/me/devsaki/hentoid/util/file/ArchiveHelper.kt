package me.devsaki.hentoid.util.file

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.system.OsConstants
import androidx.core.net.toUri
import me.devsaki.hentoid.BuildConfig
import me.devsaki.hentoid.core.READER_CACHE
import me.devsaki.hentoid.util.assertNonUiThread
import me.devsaki.hentoid.util.byteArrayOfInts
import me.devsaki.hentoid.util.network.UriParts
import me.devsaki.hentoid.util.pause
import me.devsaki.hentoid.util.startsWith
import me.zhanghai.android.libarchive.Archive
import me.zhanghai.android.libarchive.ArchiveException
import net.greypanther.natsort.CaseInsensitiveSimpleNaturalComparator
import timber.log.Timber
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.io.OutputStream
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.ConcurrentHashMap
import me.zhanghai.android.libarchive.ArchiveEntry as LaEntry

/**
 * Archive / unarchive helper
 *
 * Hendroid : the archive backend is libarchive (through me.zhanghai.android.libarchive)
 * instead of 7-Zip-JBinding, whose native code was 7-Zip 16.02 (2016) and carried
 * several known memory-safety bugs in its RAR and 7z decoders.
 * Only the formats the app actually opens (ZIP, 7z, RAR 4, RAR 5) are enabled,
 * and no compression filter is, to keep the reachable native code small.
 */
const val MIME_TYPE_ZIP = "application/zip"
const val MIME_TYPE_RAR = "application/x-rar-compressed"
const val MIME_TYPE_7Z = "application/x-7z-compressed"
const val MIME_TYPE_CBZ = "application/x-cbz"
const val MIME_TYPE_CBR = "application/x-cbr"

private val SUPPORTED_EXTENSIONS = setOf("zip", "epub", "cbz", "cbr", "cb7", "7z", "rar")

private val archiveNamesFilter = NameFilter { isArchiveExtensionSupported(getExtension(it)) }

private const val INTERRUPTION_MSG = "Extract archive INTERRUPTED"

// In Java and Kotlin, byte type is signed !
// => Converting all raw values to byte to be sure they are evaluated as expected
private val ZIP_SIGNATURE = byteArrayOfInts(0x50, 0x4B, 0x03)
private val SEVEN_ZIP_SIGNATURE = byteArrayOfInts(0x37, 0x7A, 0xBC, 0xAF, 0x27, 0x1C)
private val RAR5_SIGNATURE = byteArrayOfInts(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)
private val RAR_SIGNATURE = byteArrayOfInts(0x52, 0x61, 0x72, 0x21)

private const val BUFFER = 32 * 1024


fun getSupportedExtensions(): Set<String> {
    return SUPPORTED_EXTENSIONS
}

/**
 * Determine if the given file extension is supported by the app as an archive
 *
 * @param extension File extension to test
 * @return True if the app supports the reading of files with the given extension as archives; false if not
 */
private fun isArchiveExtensionSupported(extension: String): Boolean {
    return !SUPPORTED_EXTENSIONS.find { it.equals(extension, ignoreCase = true) }
        .isNullOrEmpty()
}

/**
 * Determine if the given file name is supported by the app as an archive
 *
 * @param fileName File name to test
 * @return True if the app supports the reading of the given file name as an archive; false if not
 */
fun isSupportedArchive(fileName: String): Boolean {
    return isArchiveExtensionSupported(getExtension(fileName))
}

/**
 * Determine if the given image MIME type is supported by the app
 *
 * @param mimeType MIME type to test
 * @return True if the app supports the reading of archives with the given MIME type; false if not
 */
fun isMimeTypeSupported(mimeType: String): Boolean {
    return (mimeType.equals(MIME_TYPE_ZIP, ignoreCase = true)
            || mimeType.equals(MIME_TYPE_RAR, ignoreCase = true)
            || mimeType.equals(MIME_TYPE_7Z, ignoreCase = true)
            || mimeType.equals(MIME_TYPE_CBZ, ignoreCase = true)
            || mimeType.equals(MIME_TYPE_CBR, ignoreCase = true)
            )
}

/**
 * Build a [NameFilter] only accepting archive files supported by the app
 *
 * @return [NameFilter] only accepting archive files supported by the app
 */
fun getArchiveNamesFilter(): NameFilter {
    return archiveNamesFilter
}


/**
 * Archive formats recognized from their header signature
 */
private enum class ArchiveFormat { ZIP, SEVEN_ZIP, RAR, RAR5 }

private const val ENCRYPTED_HEADER_HINT = "encrypt"

/**
 * Determine the format of the given binary data if it's an archive
 *
 * @param binary Archive binary header data to determine the format for
 * @return Format of the given binary data; null if not supported
 */
private fun getTypeFromArchiveHeader(binary: ByteArray): ArchiveFormat? {
    if (binary.size < 8) return null

    // In Java, byte type is signed !
    // => Converting all raw values to byte to be sure they are evaluated as expected
    return if (binary.startsWith(ZIP_SIGNATURE)) ArchiveFormat.ZIP
    else if (binary.startsWith(SEVEN_ZIP_SIGNATURE)) ArchiveFormat.SEVEN_ZIP
    else if (binary.startsWith(RAR5_SIGNATURE)) ArchiveFormat.RAR5
    else if (binary.startsWith(RAR_SIGNATURE)) ArchiveFormat.RAR
    else null
}

fun getMimeTypeFromArchiveHeader(binary: ByteArray): String {
    return when (getTypeFromArchiveHeader(binary)) {
        ArchiveFormat.ZIP -> MIME_TYPE_ZIP
        ArchiveFormat.SEVEN_ZIP -> MIME_TYPE_7Z
        ArchiveFormat.RAR, ArchiveFormat.RAR5 -> MIME_TYPE_RAR
        else -> ""
    }
}

private fun Context.detectArchiveFormat(uri: Uri): ArchiveFormat? {
    getInputStream(this, uri).use { fi ->
        val header = ByteArray(8)
        if (fi.read(header) < header.size) return null
        return getTypeFromArchiveHeader(header)
    }
}

/**
 * Get the entries of the given archive file
 *
 * @param uri    Archive file to read
 * @return List of the entries of the given archive file; an empty list if the archive file is not supported
 * @throws IOException If something horrible happens during I/O
 */
@Throws(IOException::class)
fun Context.getArchiveEntries(uri: Uri): List<ArchiveEntry> {
    assertNonUiThread()
    return when (val format = detectArchiveFormat(uri)) {
        null -> emptyList()
        ArchiveFormat.ZIP -> ZipReader(this, uri).records
        else -> getArchiveEntries(format, uri)
    }
}

/**
 * Returns if a given archive is encrypted
 *
 * @param uri    Archive file to read
 * @return True if the given archive is encrypted; false if not
 * @throws IOException If something horrible happens during I/O
 */
@Throws(IOException::class)
fun Context.isArchiveEncrypted(uri: Uri): Boolean {
    assertNonUiThread()
    val format = detectArchiveFormat(uri) ?: return false
    try {
        LibArchiveReader(this, uri, format).use { reader ->
            while (true) {
                val entry = reader.nextEntry() ?: break
                if (LaEntry.isEncrypted(entry)) return true
                if (Archive.readHasEncryptedEntries(reader.archive) > 0) return true
            }
        }
    } catch (e: ArchiveException) {
        // e.g. 7z archives whose header is encrypted can't even be listed
        if (true == e.message?.contains(ENCRYPTED_HEADER_HINT, true)) return true
        Timber.w(e)
    }
    return false
}

/**
 * Get the entries of the given archive file
 */
@Throws(IOException::class)
private fun Context.getArchiveEntries(format: ArchiveFormat, uri: Uri): List<ArchiveEntry> {
    val result = ArrayList<ArchiveEntry>()
    try {
        LibArchiveReader(this, uri, format).use { reader ->
            while (true) {
                val entry = reader.nextEntry() ?: break
                val size = if (LaEntry.sizeIsSet(entry)) LaEntry.size(entry) else 0L
                result.add(
                    ArchiveEntry(
                        LaEntry.filetype(entry) == LaEntry.AE_IFDIR,
                        entryNames(entry).first(),
                        size,
                        size,
                        time = if (LaEntry.mtimeIsSet(entry)) LaEntry.mtime(entry) * 1000 else 0L
                    )
                )
            }
        }
    } catch (e: ArchiveException) {
        Timber.w(e)
    }
    return result
}


@Throws(IOException::class)
fun Context.extractArchiveEntriesCached(
    uri: Uri,
    entriesToExtract: List<Triple<String, Long, String>>?,
    interrupt: (() -> Boolean)? = null,
    onExtract: ((Long, Uri) -> Unit)? = null,
    onComplete: (() -> Unit)? = null
) {
    return extractArchiveEntries(
        uri,
        StorageCache.createFinder(READER_CACHE),
        StorageCache.createCreator(READER_CACHE),
        entriesToExtract, interrupt, onExtract, onComplete
    )
}

@Throws(IOException::class)
fun Context.extractArchiveEntries(
    uri: Uri,
    targetFolder: File,  // We either extract on the app's persistent files folder or the app's cache folder - either way we have to deal without SAF :scream:
    entriesToExtract: List<Triple<String, Long, String>>?,
    interrupt: (() -> Boolean)? = null,
    onExtract: ((Long, Uri) -> Unit)? = null,
    onComplete: (() -> Unit)? = null
) {
    return extractArchiveEntries(
        uri,
        fileFinder = { targetFileName -> findFile(this, targetFolder.toUri(), targetFileName) },
        fileCreator = { targetFileName ->
            createFile(
                this,
                targetFolder.toUri(),
                targetFileName,
                getMimeTypeFromFileName(targetFileName),
                false
            )
        },
        entriesToExtract, interrupt, onExtract, onComplete
    )
}

/**
 * Extract the given archive entries; blocking call
 *
 * @param archive           Uri of the archive file to extract from
 * @param targetFolder      Folder to extract files to
 * @param entriesToExtract  List of entries to extract
 *      first = relative paths to the archive root
 *      second = resource identifier set by the caller (for remapping purposes)
 *      third = target file name (with extension)
 * @returns Uris of extracted files
 * @throws IOException If something horrible happens during I/O
 */
@Throws(IOException::class)
fun Context.extractArchiveEntriesBlocking(
    archive: Uri,
    targetFolder: Uri,
    entriesToExtract: List<Triple<String, Long, String>>,
    onProgress: (() -> Unit)? = null,
    interrupt: (() -> Boolean)? = null
): List<Uri> {
    // Key : Image index; Uri : fileUri
    // NB : Pivot between ID and index is entriesToExtract
    val result = ConcurrentHashMap<Int, Uri>()
    val onExtracted: (Long, Uri) -> Unit = { id, fileUri ->
        onProgress?.invoke()
        // Use the ID to detect the order of the file that was just extracted
        IntRange(0, entriesToExtract.size - 1)
            .firstOrNull { id == entriesToExtract[it].second }
            ?.let { result[it] = fileUri }
    }

    val fileCreator: (String) -> Uri? = { targetFileName ->
        createFile(
            this,
            targetFolder,
            targetFileName,
            getMimeTypeFromFileName(targetFileName),
            false
        )
    }

    // List once, search the map during extraction
    val targetFolderList = listFiles(this, targetFolder)
        .groupBy { UriParts(it.toString()).fileNameFull }
    val fileFinder: (String) -> Uri? = { targetFolderList[it]?.firstOrNull() }

    extractArchiveEntries(
        archive,
        fileFinder,
        fileCreator,
        entriesToExtract, interrupt,
        onExtracted, null
    )

    // Block calling thread until all entries are processed
    val delay = 250
    var nbPauses = 0
    var lastSize = 0
    while (result.size < entriesToExtract.size) {
        result.apply {
            if (lastSize == size) {
                // 3 seconds timeout when no progression
                if (nbPauses++ > 3.0 * 1000.0 / delay) {
                    val missingEntries =
                        entriesToExtract.filterIndexed { idx, _ -> !result.keys.contains(idx) }
                    Timber.w("Incomplete extraction for $archive - Missing ${missingEntries.size} entries")
                    missingEntries.forEach { Timber.w(it.first) }
                    throw IOException("Extraction timed out (${result.size} / ${entriesToExtract.size}) for ${archive.lastPathSegment}")
                }
            } else {
                nbPauses = 0
            }
            lastSize = size
        }
        pause(delay)
    }
    return result.entries.sortedBy { it.key }.map { it.value }
}

/**
 * Extract the given entries from the given archive file
 *
 * @param uri              Uri of the archive file to extract from
 * @param fileCreator      Method to call to create a new file to extract to
 * @param fileFinder       Method to call to find a file in the extraction location
 * @param entriesToExtract List of entries to extract; null to extract everything
 *      first = relative paths to the archive root
 *      second = resource identifier set by the caller (for remapping purposes)
 *      third = target file name, with extension
 * @param interrupt        Kill switch
 * @param onExtract        Extraction callback
 *      Long : Resource identifier set by the caller
 *      Uri : Uri of the newly created file
 * @param onComplete       Completion callback
 * @throws IOException If something horrible happens during I/O
 */
@Throws(IOException::class)
private fun Context.extractArchiveEntries(
    uri: Uri,
    fileFinder: (String) -> Uri?,
    fileCreator: (String) -> Uri?,
    entriesToExtract: List<Triple<String, Long, String>>?,
    interrupt: (() -> Boolean)? = null,
    onExtract: ((Long, Uri) -> Unit)?,
    onComplete: (() -> Unit)?
) {
    assertNonUiThread()
    val format = detectArchiveFormat(uri) ?: return

    // Requested entries, indexed on their lowercase path inside the archive
    val wanted = entriesToExtract?.groupBy { it.first.lowercase() }
    val remaining = entriesToExtract?.size ?: -1
    var nbExtracted = 0

    // TODO handle the case where the extracted elements would saturate storage space
    try {
        LibArchiveReader(this, uri, format).use { reader ->
            while (true) {
                if (true == interrupt?.invoke()) {
                    Timber.v(INTERRUPTION_MSG)
                    throw InterruptedIOException(INTERRUPTION_MSG)
                }
                if (remaining > -1 && nbExtracted >= remaining) break
                val entry = reader.nextEntry() ?: break
                // TL;DR - We don't care about folders
                // If we were coding an all-purpose extractor we would have to create folders
                // But Hentoid just wants to extract a bunch of files in one single place!
                if (LaEntry.filetype(entry) != LaEntry.AE_IFREG) continue

                val names = entryNames(entry)
                val targets: List<Pair<String, Long>> = if (wanted != null) {
                    names.firstNotNullOfOrNull { wanted[it.lowercase()] }
                        ?.map { Pair(it.third, it.second) } ?: continue
                } else {
                    listOf(Pair(names.first().replace(File.separator, "_"), 0L))
                }

                // The same archive entry might be requested under several target names
                targets.forEachIndexed { idx, (fileName, identifier) ->
                    if (idx > 0) reader.reopenAt(names) // Data can only be read once per pass
                    Timber.d("Extract archive entry ${names.first()} as $fileName")
                    val target = fileFinder.invoke(fileName) ?: fileCreator.invoke(fileName)
                    ?: throw IOException("Can't create file $fileName")
                    (getOutputStream(this, target)
                        ?: throw IOException("Can't get outputStream for $fileName")).use { out ->
                        reader.copyData(out, interrupt)
                    }
                    onExtract?.invoke(identifier, target)
                    nbExtracted++
                }
            }
        }
        onComplete?.invoke()
    } catch (e: ArchiveException) {
        Timber.w(e)
        throw IOException(e.message ?: "", e)
    }
}

/**
 * Describes an entry inside an archive
 *
 * @property path Asbolute path, extension included
 * @property size Size in bytes
 */
data class ArchiveEntry(
    val isFolder: Boolean,
    val path: String,
    val size: Long,
    val compressedSize: Long = 0L,
    var headerSize: Long = 0L,
    val offset: Long = -1L, // Offset of the entry, PK header included
    val isCompressed: Boolean = true,
    val time: Long = 0L,
    val crc: Long = 0L
) {
    val isChunkable: Boolean
        get() = !isFolder && !isCompressed && offset > -1 && (size > 0 || compressedSize > 0)

    val hasValidChunkSize: Boolean
        get() = (size > 0 && size != UInt.MAX_VALUE.toLong()) || (compressedSize > 0 && compressedSize != UInt.MAX_VALUE.toLong())

    val chunkSize: Long
        get() = if (size > 0) size else compressedSize

    fun toChunk(archiveUri: Uri): FileChunkInfo {
        return FileChunkInfo(
            archiveUri,
            path,
            offset + headerSize,
            chunkSize
        )
    }
}


/**
 * All the names an archive entry might be known under
 *
 * libarchive gives a UTF-8 name when the archive declares one; otherwise the raw bytes.
 * ZipReader (which lists ZIP archives) reads undeclared names as ISO-8859-1,
 * so that decoding is also offered for the matching of requested entries.
 */
private fun entryNames(entry: Long): List<String> {
    val result = LinkedHashSet<String>()
    LaEntry.pathnameUtf8(entry)?.let { result.add(it) }
    LaEntry.pathname(entry)?.let {
        result.add(it.toString(Charsets.UTF_8))
        result.add(it.toString(Charsets.ISO_8859_1))
    }
    if (result.isEmpty()) throw ArchiveException(Archive.ERRNO_FATAL, "Entry has no name")
    return result.toList()
}

/**
 * Sequential reader over an archive, backed by libarchive
 * Reads from a seekable file descriptor opened through the ContentResolver
 */
private class LibArchiveReader(
    private val context: Context,
    private val uri: Uri,
    private val format: ArchiveFormat
) : Closeable {
    var archive: Long = 0
        private set
    private var pfd: ParcelFileDescriptor? = null
    private var channel: FileChannel? = null
    private val readBuffer = ByteBuffer.allocateDirect(BUFFER)
    private val dataBuffer = ByteBuffer.allocateDirect(BUFFER)
    private val copyBuffer = ByteArray(BUFFER)

    init {
        open()
    }

    private fun open() {
        val fd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IOException("Can't open $uri")
        pfd = fd
        val ch = FileInputStream(fd.fileDescriptor).channel
        channel = ch
        var success = false
        archive = Archive.readNew()
        try {
            when (format) {
                ArchiveFormat.ZIP -> Archive.readSupportFormatZipSeekable(archive)
                ArchiveFormat.SEVEN_ZIP -> Archive.readSupportFormat7zip(archive)
                ArchiveFormat.RAR -> Archive.readSupportFormatRar(archive)
                ArchiveFormat.RAR5 -> Archive.readSupportFormatRar5(archive)
            }
            Archive.readSetCallbackData(archive, null)
            Archive.readSetReadCallback<Any?>(archive) { _, _ ->
                readBuffer.clear()
                val read = try {
                    ch.read(readBuffer)
                } catch (e: IOException) {
                    throw ArchiveException(Archive.ERRNO_FATAL, "read", e)
                }
                if (read < 0) null else readBuffer.apply { flip() }
            }
            Archive.readSetSkipCallback<Any?>(archive) { _, _, request ->
                try {
                    val target = (ch.position() + request).coerceAtMost(ch.size())
                    val skipped = target - ch.position()
                    ch.position(target)
                    skipped
                } catch (e: IOException) {
                    throw ArchiveException(Archive.ERRNO_FATAL, "skip", e)
                }
            }
            Archive.readSetSeekCallback<Any?>(archive) { _, _, offset, whence ->
                try {
                    val newPosition = when (whence) {
                        OsConstants.SEEK_SET -> offset
                        OsConstants.SEEK_CUR -> ch.position() + offset
                        OsConstants.SEEK_END -> ch.size() + offset
                        else -> throw ArchiveException(Archive.ERRNO_FATAL, "whence $whence")
                    }
                    if (newPosition < 0) throw ArchiveException(Archive.ERRNO_FATAL, "seek < 0")
                    ch.position(newPosition)
                    newPosition
                } catch (e: IOException) {
                    if (e is ArchiveException) throw e
                    throw ArchiveException(Archive.ERRNO_FATAL, "seek", e)
                }
            }
            Archive.readOpen1(archive)
            success = true
        } finally {
            if (!success) close()
        }
    }

    /**
     * @return Native handle of the next entry; null if there are no more entries
     */
    fun nextEntry(): Long? {
        val entry = Archive.readNextHeader(archive)
        return if (0L == entry) null else entry
    }

    /**
     * Start over and stop at the entry with the given names
     */
    fun reopenAt(names: List<String>) {
        close()
        open()
        while (true) {
            val entry = nextEntry() ?: throw IOException("Entry not found again : ${names.first()}")
            if (entryNames(entry) == names) return
        }
    }

    /**
     * Copy the data of the current entry to the given stream
     */
    fun copyData(out: OutputStream, interrupt: (() -> Boolean)?) {
        while (true) {
            if (true == interrupt?.invoke()) throw InterruptedIOException(INTERRUPTION_MSG)
            dataBuffer.clear()
            Archive.readData(archive, dataBuffer)
            dataBuffer.flip()
            val length = dataBuffer.remaining()
            if (length <= 0) return
            dataBuffer.get(copyBuffer, 0, length)
            out.write(copyBuffer, 0, length)
        }
    }

    override fun close() {
        if (archive != 0L) {
            try {
                Archive.readFree(archive)
            } catch (e: ArchiveException) {
                Timber.w(e)
            }
            archive = 0
        }
        channel?.close()
        channel = null
        pfd?.close()
        pfd = null
    }
}

fun getArchivedFileName(archiveUri: String, fileUri: String): String {
    val uri = fileUri.toUri()
    return if (uri.authority == BuildConfig.FILECHUNK_AUTHORITY) {
        FileChunkInfo.fromUri(uri).displayName
    } else {
        val encoded = fileUri.replace(archiveUri + File.separator, "")
        URLDecoder.decode(encoded, "UTF-8")
    }
}


/**
 * Comparator to be used to sort archive entries according to their names
 */
class InnerNameNumberArchiveComparator : Comparator<ArchiveEntry> {
    override fun compare(o1: ArchiveEntry, o2: ArchiveEntry): Int {
        return CaseInsensitiveSimpleNaturalComparator.getInstance<CharSequence>()
            .compare(o1.path, o2.path)
    }
}