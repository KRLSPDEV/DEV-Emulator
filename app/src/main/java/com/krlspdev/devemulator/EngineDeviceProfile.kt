package com.krlspdev.devemulator

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * Conservative device capability report for selecting a future Wine/Box64 backend.
 *
 * This class reports Android-visible facts only. It does not claim that a GPU
 * driver, Wine build, Box64 build, or Windows game is compatible.
 */
internal data class EngineDeviceProfile(
    val manufacturer: String,
    val model: String,
    val soc: String,
    val supportedAbis: List<String>,
    val primaryAbi: String,
    val is64BitArm: Boolean,
    val hasVulkanFeature: Boolean,
    val recommendedCpuBackend: String,
    val graphicsBackendStatus: String
) {
    companion object {
        fun detect(context: Context): EngineDeviceProfile {
            val abis = Build.SUPPORTED_ABIS.toList()
            val primaryAbi = abis.firstOrNull() ?: "unknown"
            val arm64 = abis.any { it.equals("arm64-v8a", ignoreCase = true) }
            val hasVulkan = context.packageManager.hasSystemFeature(
                PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL
            )

            @Suppress("DEPRECATION")
            val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Build.SOC_MODEL.ifBlank { Build.HARDWARE }
            } else {
                Build.HARDWARE
            }

            return EngineDeviceProfile(
                manufacturer = Build.MANUFACTURER.orEmpty(),
                model = Build.MODEL.orEmpty(),
                soc = soc,
                supportedAbis = abis,
                primaryAbi = primaryAbi,
                is64BitArm = arm64,
                hasVulkanFeature = hasVulkan,
                recommendedCpuBackend = if (arm64) "Box64 candidate (runtime required)" else "Unsupported by current ARM64 plan",
                graphicsBackendStatus = if (hasVulkan) {
                    "Vulkan advertised by Android; renderer compatibility still unverified"
                } else {
                    "Vulkan feature not advertised; OpenGL ES backend must be tested"
                }
            )
        }
    }
}
