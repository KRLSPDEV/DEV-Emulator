package com.krlspdev.devemulator

import android.content.Context
import android.os.Build
import java.io.File

internal data class RuntimeStatus(
    val available: Boolean,
    val cpuAbi: String,
    val engine: String,
    val detail: String
)

internal object WindowsRuntime {
    fun inspect(context: Context): RuntimeStatus {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
        if (!abi.equals("arm64-v8a", ignoreCase = true)) {
            return RuntimeStatus(
                false, abi, "Unsupported ABI",
                "The current Box64 runtime plan requires 64-bit ARM. Detected: $abi."
            )
        }

        val layout = WindowsProcessRunner.layout(context)
        val missing = buildList {
            if (!layout.box64.isFile) add("Box64")
            if (!layout.wine.isFile) add("Wine")
            if (!layout.rootfs.isDirectory) add("Linux root filesystem")
            if (!layout.box64.canExecute()) add("executable Box64 permissions")
        }
        if (missing.isNotEmpty()) {
            return RuntimeStatus(
                false, abi, "Runtime incomplete",
                "Missing runtime components: ${missing.joinToString()}. Install a compatible ARM64 Box64 build, x86_64 Wine build, and Linux root filesystem before launching games."
            )
        }

        return RuntimeStatus(
            true, abi, "Box64 + Wine detected",
            "Core files are present. This does not certify GPU, audio, input, or game compatibility."
        )
    }

    fun launch(
        context: Context,
        executable: File,
        arguments: List<String> = emptyList()
    ): Result<Unit> {
        val status = inspect(context)
        if (!status.available) {
            return Result.failure(IllegalStateException(status.detail))
        }
        return WindowsProcessRunner.start(context, executable, arguments).map { Unit }
    }
}
