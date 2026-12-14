package com.krlspdev.devemulator

import android.content.Context
import org.json.JSONArray
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

internal data class ModInstallResult(
    val installedFiles: Int,
    val gameName: String,
    val activation: String
)

/**
 * Installs only files explicitly listed in devemulator-mod.json.
 * Caller must obtain a writable game directory from the user. This deliberately
 * avoids guessing a game's folder or replacing unlisted files.
 *
 * Manifest example:
 * {
 *   "id":"example.patch",
 *   "name":"Example Patch",
 *   "targetGame":"Example Game",
 *   "installFiles":[
 *     {"source":"payload/mod.dll","target":"mods/mod.dll"}
 *   ]
 * }
 */
internal object GameModInstaller {
    fun install(
        context: Context,
        modFolder: File,
        gameRoot: File,
        gameName: String
    ): Result<ModInstallResult> = runCatching {
        require(gameRoot.isDirectory && gameRoot.canWrite()) {
            "Choose a writable game installation folder first."
        }
        val manifest = File(modFolder, "devemulator-mod.json")
        require(manifest.isFile && manifest.length() <= 64 * 1024) {
            "This mod has no valid DEV Emulator install manifest. Automatic install is unavailable."
        }
        val json = org.json.JSONObject(manifest.readText())
        val target = json.optString("targetGame").trim()
        require(target.equals(gameName, ignoreCase = true)) {
            "This mod targets $target, not $gameName."
        }
        val mappings = json.optJSONArray("installFiles")
            ?: error("Manifest has no installFiles list. This mod needs a game-specific installer.")
        require(mappings.length() in 1..2000) { "Invalid install file count." }

        val canonicalMod = modFolder.canonicalFile
        val canonicalGame = gameRoot.canonicalFile
        val backupRoot = File(context.filesDir, "mod-backups/${json.optString("id")}/${gameName.hashCode()}")
        backupRoot.mkdirs()
        var installed = 0
        val written = mutableListOf<File>()
        try {
            for (i in 0 until mappings.length()) {
                val item = mappings.getJSONObject(i)
                val source = File(modFolder, item.getString("source")).canonicalFile
                val destination = File(gameRoot, item.getString("target")).canonicalFile
                require(source.path.startsWith(canonicalMod.path + File.separator) && source.isFile) {
                    "Mod source path is invalid."
                }
                require(destination.path.startsWith(canonicalGame.path + File.separator)) {
                    "Install target escapes the selected game folder."
                }
                require(!destination.exists() || destination.isFile) {
                    "Install target is not a regular file."
                }
                val relative = canonicalGame.toPath().relativize(destination.toPath()).toString()
                val backup = File(backupRoot, relative)
                if (destination.exists()) {
                    backup.parentFile?.mkdirs()
                    FileInputStream(destination).use { input ->
                        FileOutputStream(backup).use { output -> input.copyTo(output) }
                    }
                }
                destination.parentFile?.mkdirs()
                FileInputStream(source).use { input ->
                    FileOutputStream(destination).use { output -> input.copyTo(output) }
                }
                written += destination
                installed++
            }
        } catch (error: Throwable) {
            written.forEach { it.delete() }
            backupRoot.walkBottomUp().filter { it.isFile }.forEach { backup ->
                val relative = backup.relativeTo(backupRoot)
                val original = File(gameRoot, relative.path)
                original.parentFile?.mkdirs()
                backup.copyTo(original, overwrite = true)
            }
            throw error
        }
        ModInstallResult(installed, gameName, "Installed; restart the game to load changes.")
    }

    fun activationGuidance(): String =
        "Mods installed while a game is running are not hot-loaded. Restart the game unless its own mod loader explicitly supports live reload."
}
