package com.krlspdev.devemulator

import android.content.Context
import android.os.Build
import java.io.File

/**
 * Runtime boundary for the future Wine + Box64 backend.
 *
 * The app must never report a game as launchable unless the matching native
 * runtime libraries and executable are actually packaged and loadable.
 */
internal data class RuntimeStatus(
    val available: Boolean,
    val cpuAbi: String,
    val engine: String,
    val detail: String
)

internal object WindowsRuntime {
    private const val NATIVE_LIBRARY = "devwindows"
    private const val ENGINE_DIR = "windows-runtime"

    fun inspect(context: Context): RuntimeStatus {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
        val nativeDir = File(context.applicationInfo.nativeLibraryDir ?: "")
        val bridge = File(nativeDir, "lib$NATIVE_LIBRARY.so")
        val runtimeRoot = File(context.filesDir, ENGINE_DIR)
        val wine = File(runtimeRoot, "bin/wine")
        val box64 = File(runtimeRoot, "bin/box64")

        if (!abi.equals("arm64-v8a", ignoreCase = true)) {
            return RuntimeStatus(false, abi, "Not installed", "This build currently targets ARM64. Detected ABI: $abi.")
        }
        if (!bridge.isFile || !wine.isFile || !box64.isFile) {
            return RuntimeStatus(
                false, abi, "Wine + Box64 not installed",
                "The ARM64 native bridge, Wine executable, and Box64 executable are not packaged. Windows games cannot launch yet."
            )
        }
        return RuntimeStatus(
            true, abi, "Wine + Box64 detected",
            "Runtime files are present. Game launch still requires a compatible graphics backend and per-game testing."
        )
    }

    fun launch(context: Context, executable: File, arguments: List<String> = emptyList()): Result<Unit> {
        val status = inspect(context)
        if (!status.available) return Result.failure(IllegalStateException(status.detail))
        if (!executable.isFile) return Result.failure(IllegalArgumentException("Game executable was not found."))
        // Deliberately fail closed until the JNI bridge and process supervision are implemented.
        return Result.failure(UnsupportedOperationException(
            "Runtime files were detected, but process launch is not enabled in this build. No game was started."
        ))
    }
}
