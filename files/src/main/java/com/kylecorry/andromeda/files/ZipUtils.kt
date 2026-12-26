package com.kylecorry.andromeda.files

import com.kylecorry.andromeda.core.tryOrNothing
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object ZipUtils {

    /**
     * Zip files to a stream - does not support zipping directories yet
     */
    fun zip(toFile: File, vararg files: File, excludedFiles: List<File> = emptyList()) {
        zip(FileOutputStream(toFile), files = files, excludedFiles)
    }

    /**
     * Zip files to a stream
     */
    fun zip(toStream: OutputStream, vararg files: File, excludedFiles: List<File> = emptyList()) {
        val saver = FileSaver(false)
        val zip = ZipOutputStream(toStream)
        zip.use {
            files.forEach { file ->
                addFileToZip(zip, file, saver, excludedFiles = excludedFiles.map { it.path })
            }
        }
    }

    private fun addFileToZip(
        zip: ZipOutputStream,
        file: File,
        saver: FileSaver,
        rootPath: String = "",
        excludedFiles: List<String> = emptyList()
    ) {
        if (excludedFiles.contains(file.path)) {
            return
        }

        if (file.isDirectory) {
            file.listFiles()?.forEach {
                addFileToZip(zip, it, saver, rootPath + file.name + "/", excludedFiles)
            }
        } else {
            val entry = ZipEntry(rootPath + file.name)
            zip.putNextEntry(entry)
            saver.save(file, zip)
        }
    }

    fun unzip(fromFile: File, toDirectory: File, maxCount: Int = Int.MAX_VALUE) {
        unzip(FileInputStream(fromFile), toDirectory, maxCount)
    }

    inline fun unzip(
        fromStream: InputStream,
        toDirectory: File,
        maxCount: Int = Int.MAX_VALUE,
        onUnzip: (file: File) -> Unit = {}
    ) {
        extract(fromStream, toDirectory, maxCount, null, onUnzip)
    }

    fun unzip(fromFile: File, toDirectory: File, limits: ZipLimits) {
        unzip(FileInputStream(fromFile), toDirectory, limits)
    }

    /**
     * Throws [ZipLimitExceededException] on overflow. Files may already have been written.
     * Preflight with [list] on the same archive before modifying existing data.
     */
    inline fun unzip(
        fromStream: InputStream,
        toDirectory: File,
        limits: ZipLimits,
        onUnzip: (file: File) -> Unit = {}
    ) {
        extract(fromStream, toDirectory, limits.maxCount, limits, onUnzip)
    }

    @PublishedApi
    internal inline fun extract(
        fromStream: InputStream,
        toDirectory: File,
        maxCount: Int,
        limits: ZipLimits?,
        onUnzip: (file: File) -> Unit
    ) {
        val extractionDirectory = toDirectory.canonicalFile
        readEntries(fromStream, maxCount, limits) { entry, copy ->
            val dest = File(extractionDirectory, entry.name).canonicalFile
            require(
                dest == extractionDirectory ||
                        dest.path.startsWith("${extractionDirectory.path}${File.separator}")
            ) {
                "ZIP entry is outside the extraction directory: ${entry.name}"
            }
            if (entry.isDirectory) {
                if (!dest.exists()) {
                    dest.mkdirs()
                }
                copy(null)
            } else {
                val parent = dest.parentFile
                if (parent?.exists() == false) {
                    parent.mkdirs()
                }
                if (!dest.exists()) {
                    dest.createNewFile()
                }

                dest.outputStream().use { copy(it) }
                onUnzip(dest)
            }
        }
    }

    fun list(zipFile: File, maxCount: Int = Int.MAX_VALUE): List<ZipFile> {
        return list(FileInputStream(zipFile), maxCount)
    }

    fun list(zipStream: InputStream, maxCount: Int = Int.MAX_VALUE): List<ZipFile> {
        return listEntries(zipStream, maxCount, null)
    }

    fun list(zipFile: File, limits: ZipLimits): List<ZipFile> {
        return list(FileInputStream(zipFile), limits)
    }

    /** Reads all entry data and throws [ZipLimitExceededException] if any limit is exceeded. */
    fun list(zipStream: InputStream, limits: ZipLimits): List<ZipFile> {
        return listEntries(zipStream, limits.maxCount, limits)
    }

    private fun listEntries(stream: InputStream, maxCount: Int, limits: ZipLimits?): List<ZipFile> {
        val files = mutableListOf<ZipFile>()
        readEntries(stream, maxCount, limits) { entry, copy ->
            copy(null)
            files.add(ZipFile(File(entry.name), entry.isDirectory))
        }
        return files
    }

    @PublishedApi
    internal inline fun readEntries(
        stream: InputStream,
        maxCount: Int,
        limits: ZipLimits?,
        process: (ZipEntry, (OutputStream?) -> Unit) -> Unit
    ) {
        ZipInputStream(stream).use { zip ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var remaining = limits?.maxBytes ?: Long.MAX_VALUE
            var remainingNames = limits?.maxNameLengthTotal ?: Int.MAX_VALUE
            var count = 0
            while (true) {
                val entry = zip.nextEntry ?: break
                if (count >= maxCount) {
                    if (limits == null) break
                    throw ZipLimitExceededException("Too many ZIP entries")
                }
                count++
                if (limits != null) {
                    remainingNames -= entry.name.length
                    if (remainingNames < 0) {
                        throw ZipLimitExceededException("ZIP entry names exceed the limit")
                    }
                }
                process(entry) { output ->
                    while (true) {
                        val read = zip.read(buffer)
                        if (read < 0) break
                        if (read > remaining) {
                            throw ZipLimitExceededException("Uncompressed ZIP data exceeds the limit")
                        }
                        remaining -= read
                        output?.write(buffer, 0, read)
                    }
                }
            }
        }
    }

    inline fun ZipInputStream.forEach(fn: (entry: ZipEntry) -> Boolean) {
        use {
            var entry = nextEntry
            var shouldContinue = true
            while (entry != null && shouldContinue) {
                shouldContinue = fn(entry)
                entry = nextEntry
            }
            tryOrNothing {
                closeEntry()
            }
        }
    }

}
