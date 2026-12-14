package com.krlspdev.devemulator

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.github.junrar.Junrar
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipInputStream

private const val MAX_MOD_ENTRIES = 10_000
private const val MAX_MOD_EXPANDED_BYTES = 512L * 1024L * 1024L

/**
 * Extracts supported user-selected mod archives into app-private storage.
 * RAR extraction is isolated in a fresh private temporary directory.
 */
internal fun extractZipModArchive(context: Context, uri: Uri): String {
    val resolver = context.contentResolver
    val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        ?: uri.lastPathSegment ?: "custom-mod.zip"
    val lowerName = displayName.lowercase(Locale.ROOT)
    val extension = lowerName.substringAfterLast('.', "")
    require(extension in setOf("zip", "jar", "7z", "rar")) {
        "Unsupported archive: $displayName. Supported formats: ZIP, JAR, 7Z, RAR."
    }

    val tempArchive = File(context.cacheDir, "mod-import-${System.nanoTime()}.$extension")
    resolver.openInputStream(uri)?.use { input ->
        FileOutputStream(tempArchive).use { output -> input.copyTo(output) }
    } ?: error("Cannot open selected archive.")

    val baseName = displayName.substringBeforeLast('.')
        .replace(Regex("[^A-Za-z0-9._-]"), "_").take(48).ifBlank { "custom_mod" }
    val root = File(context.filesDir, "mods").apply { mkdirs() }
    var destination = File(root, baseName)
    var suffix = 2
    while (destination.exists()) destination = File(root, "${baseName}_${suffix++}")
    check(destination.mkdirs()) { "Could not create mod folder." }

    try {
        val stats = when (extension) {
            "zip", "jar" -> extractZip(tempArchive, destination)
            "7z" -> extractSevenZip(tempArchive, destination)
            "rar" -> {
                // Junrar extracts into an isolated app-private directory; validate the
                // resulting tree before it is accepted into the mod library.
                Junrar.extract(tempArchive, destination)
                validateExtractedTree(destination)
            }
            else -> error("Unsupported archive.")
        }
        File(destination, ".devemulator-mod-import").writeText(
            "Imported: $displayName\nFiles: ${stats.first}\nExpanded bytes: ${stats.second}\n"
        )
        return "$displayName • ${stats.first} files"
    } catch (error: Throwable) {
        destination.deleteRecursively()
        throw error
    } finally {
        tempArchive.delete()
    }
}

private fun safeOutput(root: File, entryName: String): File {
    require(entryName.isNotBlank()) { "Archive contains an empty path." }
    val output = File(root, entryName)
    val canonicalRoot = root.canonicalFile
    val canonicalOutput = output.canonicalFile
    require(canonicalOutput.path.startsWith(canonicalRoot.path + File.separator) ||
        canonicalOutput == canonicalRoot) { "Archive contains an unsafe file path." }
    return output
}

private fun extractZip(archive: File, destination: File): Pair<Int, Long> {
    var entries = 0
    var bytes = 0L
    ZipInputStream(archive.inputStream().buffered()).use { zip ->
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val entry = zip.nextEntry ?: break
            entries++
            require(entries <= MAX_MOD_ENTRIES) { "Archive contains too many files." }
            val output = safeOutput(destination, entry.name)
            if (entry.isDirectory) output.mkdirs() else {
                output.parentFile?.mkdirs()
                FileOutputStream(output).use { stream ->
                    while (true) {
                        val count = zip.read(buffer)
                        if (count < 0) break
                        bytes += count
                        require(bytes <= MAX_MOD_EXPANDED_BYTES) { "Expanded archive exceeds 512 MB." }
                        stream.write(buffer, 0, count)
                    }
                }
            }
            zip.closeEntry()
        }
    }
    require(entries > 0) { "Archive is empty or invalid." }
    return entries to bytes
}

private fun extractSevenZip(archive: File, destination: File): Pair<Int, Long> {
    var entries = 0
    var bytes = 0L
    SevenZFile(archive).use { seven ->
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val entry = seven.nextEntry ?: break
            entries++
            require(entries <= MAX_MOD_ENTRIES) { "Archive contains too many files." }
            val output = safeOutput(destination, entry.name)
            if (entry.isDirectory) output.mkdirs() else {
                output.parentFile?.mkdirs()
                FileOutputStream(output).use { stream ->
                    while (true) {
                        val count = seven.read(buffer)
                        if (count < 0) break
                        bytes += count
                        require(bytes <= MAX_MOD_EXPANDED_BYTES) { "Expanded archive exceeds 512 MB." }
                        stream.write(buffer, 0, count)
                    }
                }
            }
        }
    }
    require(entries > 0) { "Archive is empty or invalid." }
    return entries to bytes
}

private fun validateExtractedTree(root: File): Pair<Int, Long> {
    var entries = 0
    var bytes = 0L
    val canonicalRoot = root.canonicalFile
    root.walkTopDown().forEach { item ->
        val canonical = item.canonicalFile
        require(canonical.path.startsWith(canonicalRoot.path)) { "RAR contains an unsafe file path." }
        if (item.isFile) {
            entries++
            bytes += item.length()
            require(entries <= MAX_MOD_ENTRIES) { "Archive contains too many files." }
            require(bytes <= MAX_MOD_EXPANDED_BYTES) { "Expanded archive exceeds 512 MB." }
        }
    }
    require(entries > 0) { "Archive is empty or invalid." }
    return entries to bytes
}
