package com.krlspdev.devemulator

import org.json.JSONObject
import java.io.File

internal data class ModPackageInfo(
    val id: String,
    val name: String,
    val version: String,
    val targetGame: String,
    val installHint: String,
    val entryFileCount: Int
)

internal object ModPackageLoader {
    private const val MANIFEST = "devemulator-mod.json"

    /**
     * Reads metadata from an extracted mod folder. It does not execute scripts
     * or copy files into a game automatically: install layouts are game-specific.
     */
    fun inspect(folder: File): Result<ModPackageInfo> = runCatching {
        require(folder.isDirectory) { "Mod folder does not exist." }
        val manifest = File(folder, MANIFEST)
        require(manifest.isFile) { "No $MANIFEST found. Import is complete, but this mod has no DEV Emulator package metadata." }
        require(manifest.length() <= 64 * 1024) { "Mod manifest is too large." }
        val json = JSONObject(manifest.readText())
        val id = json.optString("id").trim()
        val name = json.optString("name").trim()
        val version = json.optString("version", "unknown").trim()
        val target = json.optString("targetGame").trim()
        val hint = json.optString("installHint", "Manual/game-specific installation required").trim()
        require(id.matches(Regex("[A-Za-z0-9._-]{1,80}"))) { "Invalid mod id." }
        require(name.isNotBlank() && target.isNotBlank()) { "Manifest must include name and targetGame." }
        val files = folder.walkTopDown().count { it.isFile && it.name != MANIFEST }
        ModPackageInfo(id, name, version, target, hint, files)
    }
}
