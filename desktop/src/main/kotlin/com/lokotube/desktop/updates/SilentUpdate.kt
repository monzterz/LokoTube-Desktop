/**
 * LOKOTUBE (C) 2026, derived from Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.lokotube.desktop.updates

import com.lokotube.desktop.Os
import java.io.File

/**
 * Windows' silent self-update: the downloaded installer is run through msiexec (MSI) or its own
 * /q flag (the .exe) right after the app has exited, so the files it replaces are not in use.
 *
 * This needs no administrator rights because the MSI is built per-user (perUserInstall in
 * build.gradle.kts): msiexec /qn for a per-user install shows no UAC prompt. The fixed
 * upgradeUuid makes the new version replace the old one in place; the user's data lives in their
 * profile folder and is untouched.
 */
object SilentUpdate {
    /** Whether this asset can be installed quietly (only the Windows installers can). */
    fun canSilentlyInstall(assetName: String): Boolean =
        Os.isWindows && (assetName.lowercase().endsWith(".msi") || assetName.lowercase().endsWith(".exe"))

    /**
     * Launches the installer with a 2-second delay and returns immediately; the caller must exit
     * the app right away so the delayed command finds the old files free. False when the launch
     * could not be arranged (the caller falls back to just revealing the downloaded file).
     */
    fun applyAfterExit(installer: File): Boolean {
        if (!Os.isWindows || !installer.isFile) return false
        return runCatching {
            val quoted = installer.absolutePath
            if (installer.name.lowercase().endsWith(".msi")) {
                // /qn: no wizard, no UAC (per-user MSI). A log beside the installer helps when
                // an install misbehaves.
                val log = File(installer.parentFile, installer.nameWithoutExtension + "-install.log")
                ProcessBuilder(
                    "cmd.exe", "/c",
                    "timeout", "/t", "2", "/nobreak", ">nul", "&",
                    "msiexec", "/i", quoted, "/qn", "/l*v", log.absolutePath,
                ).apply {
                    redirectErrorStream(true)
                    redirectOutput(ProcessBuilder.Redirect.DISCARD)
                }.start()
            } else {
                // The jpackage .exe installer accepts /q for a quiet install.
                ProcessBuilder(
                    "cmd.exe", "/c",
                    "timeout", "/t", "2", "/nobreak", ">nul", "&",
                    quoted, "/q",
                ).apply {
                    redirectErrorStream(true)
                    redirectOutput(ProcessBuilder.Redirect.DISCARD)
                }.start()
            }
            true
        }.getOrDefault(false)
    }
}
