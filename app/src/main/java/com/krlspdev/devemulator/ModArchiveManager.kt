package com.krlspdev.devemulator

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Imports ZIP/JAR mod archives into app-private storage.
 * Rejects path traversal, excessive entry counts, and oversized expanded data.
 * This extracts files only; it does not install or activate game-specific mods.
 */
internal fun extractZipModArchive(context: Context, uri: Uri): String {
    val resolver = context.contentResolver
    val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: uri.lastPathSegment ?: "custom-mod.zip"
    val lowerName = displayName.lowercase(Locale.ROOT)
    require(lowerName.endsWith(".zip") || lowerName.endsWith(".jar")) {
        "Unsupported archive: $displayName. ZIP/JAR only for now; RAR/7Z are not enabled yet."
    }

    val baseName = displayName.substringBeforeLast('.')
        .replace(Regex("[^A-Za-z0-9._-]"), "_")
        .take(48)
        .ifBlank { "custom_mod" }
    val root = File(context.filesDir, "mods").apply { mkdirs() }
    var destination = File(root, baseName)
    var suffix = 2
    while (destination.exists()) {
        destination = File(root, "${baseName}_${suffix++}")
    }
    check(destination.mkdirs()) { "Could not create mod folder." }

    var entryCount = 0
    var expandedBytes = 0L
    try {
        val input = resolver.openInputStream(uri) ?: error("Cannot open selected archive.")
        input.use { raw ->
            ZipInputStream(raw.buffered()).use { zip ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entryCount++
                    require(entryCount <= 10_000) { "Archive contains too many files." }

                    val outputFile = File(destination, entry.name)
                    val canonicalRoot = destination.canonicalFile
                    val canonicalOutput = outputFile.canonicalFile
                    require(canonicalOutput.path.startsWith(canonicalRoot.path + File.separator) ||
                        canonicalOutput == canonicalRoot) {
                        "Archive contains an unsafe file path."
                    }

                    if (entry.isDirectory) {
                        outputFile.mkdirs()
                    } else {
                        outputFile.parentFile?.mkdirs()
                        FileOutputStream(outputFile).use { output ->
                            while (true) {
                                val count = zip.read(buffer)
                                if (count < 0) break
                                expandedBytes += count
                                require(expandedBytes <= 512L * 1024L * 1024L) {
                                    "Expanded archive exceeds the 512 MB safety limit."
                                }
                                output.write(buffer, 0, count)
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
        }
        require(entryCount > 0) { "Archive is empty or invalid." }
        File(destination, ".devemulator-mod-import").writeText("Imported: $displayName\nFiles: $entryCount\n")
        return "$displayName • $entryCount files"
    } catch (error: Throwable) {
        destination.deleteRecursively()
        throw error
    }
}
