package com.krlspdev.devemulator

import android.content.Context
import java.io.File
import java.io.IOException

/**
 * Starts a Windows executable through an installed ARM64 Box64 + x86_64 Wine
 * runtime. This is a real process adapter, but it requires the complete
 * runtime payload to be installed separately; this project does not bundle it.
 */
internal object WindowsProcessRunner {
    data class Layout(
        val root: File,
        val rootfs: File,
        val box64: File,
        val wine: File,
        val games: File,
        val winePrefix: File
    )

    data class Session(
        val process: Process,
        val executable: File,
        val command: List<String>,
        val logFile: File
    )

    fun layout(context: Context): Layout {
        val root = File(context.filesDir, "windows-runtime")
        val rootfs = File(root, "rootfs")
        return Layout(
            root = root,
            rootfs = rootfs,
            box64 = File(root, "bin/box64"),
            wine = File(rootfs, "usr/bin/wine"),
            games = File(rootfs, "home/dev/games"),
            winePrefix = File(rootfs, "home/dev/.wine")
        )
    }

    fun start(
        context: Context,
        gameExecutable: File,
        arguments: List<String> = emptyList()
    ): Result<Session> = runCatching {
        val abi = android.os.Build.SUPPORTED_ABIS.firstOrNull()
        require(abi == "arm64-v8a") {
            "This runtime package currently requires a 64-bit ARM Android device."
        }

        val paths = layout(context)
        require(paths.box64.isFile) { "Box64 is missing: ${paths.box64.path}" }
        require(paths.wine.isFile) { "Wine is missing: ${paths.wine.path}" }
        require(paths.rootfs.isDirectory) { "The Linux root filesystem is not installed." }
        require(gameExecutable.isFile) { "The selected Windows executable does not exist." }

        val rootCanonical = paths.rootfs.canonicalFile
        val gameCanonical = gameExecutable.canonicalFile
        require(gameCanonical.toPath().startsWith(rootCanonical.toPath())) {
            "The game must be installed inside DEV Emulator's runtime game directory."
        }
        require(gameCanonical.extension.equals("exe", ignoreCase = true)) {
            "Select a Windows .exe file."
        }
        require(paths.box64.canExecute()) {
            "Box64 is present but not executable. Runtime installation is incomplete."
        }

        paths.winePrefix.mkdirs()
        val command = buildList {
            add(paths.box64.absolutePath)
            add("-L")
            add(paths.rootfs.absolutePath)
            add(paths.wine.absolutePath)
            add(gameCanonical.absolutePath)
            addAll(arguments)
        }

        val logDirectory = File(context.filesDir, "logs").apply { mkdirs() }
        val logFile = File(logDirectory, "game-${System.currentTimeMillis()}.log")
        val processBuilder = ProcessBuilder(command)
            .directory(gameCanonical.parentFile)
            .redirectErrorStream(true)
            .redirectOutput(logFile)

        val env = processBuilder.environment()
        env["HOME"] = File(paths.rootfs, "home/dev").absolutePath
        env["WINEPREFIX"] = paths.winePrefix.absolutePath
        env["BOX64_LD_LIBRARY_PATH"] = listOf(
            File(paths.rootfs, "lib"),
            File(paths.rootfs, "usr/lib"),
            File(paths.rootfs, "usr/lib/aarch64-linux-gnu")
        ).filter { it.isDirectory }.joinToString(File.pathSeparator)
        env["PATH"] = listOf(
            File(paths.root, "bin").absolutePath,
            File(paths.rootfs, "usr/bin").absolutePath,
            "/system/bin"
        ).joinToString(File.pathSeparator)

        val process = processBuilder.start()
        Session(process, gameCanonical, command, logFile)
    }.recoverCatching { error ->
        if (error is IOException) {
            throw IOException("Could not start Box64/Wine: ${error.message}", error)
        }
        throw error
    }
}
