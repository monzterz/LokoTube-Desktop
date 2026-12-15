import java.security.MessageDigest
import java.util.Base64
import java.util.Properties
import java.io.File
import java.net.URI
import java.util.zip.ZipFile
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.4.20"
    kotlin("plugin.serialization") version "2.4.20"
    kotlin("plugin.compose") version "2.4.20"
    id("org.jetbrains.compose") version "1.12.2"
}

repositories {
    google()
    mavenCentral()
    maven("https://jitpack.io")
}

kotlin {
    jvmToolchain(21)
    // The YouTube Music client is plain Kotlin: shared with the Android app, source for source.
    sourceSets["main"].kotlin.srcDir("../innertube/src/main/kotlin")
}

/**
 * The translator key sealed with AES-GCM, so the app carries no readable copy; SealedKey.kt opens
 * it and must use the same pepper (as the Android app does). Salt and IV come from the key itself,
 * so the same key gives the same code and builds stay cacheable.
 */
fun sealKey(key: String): String {
    if (key.isEmpty()) return ""
    val seed = MessageDigest.getInstance("SHA-256").digest("lokotube-seal:$key".toByteArray(Charsets.UTF_8))
    val salt = seed.copyOfRange(0, 16)
    val iv = seed.copyOfRange(16, 28)
    val secret = MessageDigest.getInstance("SHA-256").digest(salt + "LokoTube/lyrics/translator/2026".toByteArray(Charsets.UTF_8))
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(secret, "AES"), GCMParameterSpec(128, iv))
    return Base64.getEncoder().encodeToString(salt + iv + cipher.doFinal(key.toByteArray(Charsets.UTF_8)))
}

val appVersion = "0.2.8"

val secretsDir = layout.buildDirectory.dir("generated/secrets")
val generateSecrets by tasks.registering {
    val source = rootProject.file("../local.properties")
    // The built-in key, sealed (see app/build.gradle.kts); a key in local.properties takes its place.
    val sealedFile = rootProject.file("../secrets/translator.sealed")
    if (sealedFile.exists()) inputs.file(sealedFile)
    val target = secretsDir.map { it.file("com/lokotube/desktop/BuildSecrets.kt") }
    if (source.exists()) inputs.file(source)
    outputs.file(target)
    doLast {
        val values = Properties().apply { if (source.exists()) source.inputStream().use(::load) }
        fun setting(name: String, default: String) = (values.getProperty(name) ?: System.getenv(name))?.trim()?.takeIf { it.isNotBlank() } ?: default
        val file = target.get().asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            package com.lokotube.desktop

            internal object BuildSecrets {
                private const val AI_KEY_SEALED = "${setting("LOKOTUBE_AI_KEY", "").let { if (it.isNotEmpty()) sealKey(it) else sealedFile.takeIf { f -> f.isFile }?.readText()?.trim().orEmpty() }}"
                val AI_KEY: String by lazy { SealedKey.open(AI_KEY_SEALED) }
                const val AI_BASE_URL = "${setting("LOKOTUBE_AI_BASE_URL", "https://generativelanguage.googleapis.com/v1beta/openai/")}"
                const val AI_MODEL = "${setting("LOKOTUBE_AI_MODEL", "gemini-flash-lite-latest")}"
                const val AI_FALLBACK_MODELS = "${setting("LOKOTUBE_AI_FALLBACK_MODELS", "gemini-3.5-flash-lite,gemini-3.8-flash,gemini-flash-latest")}"
                const val VERSION = "$appVersion"
            }
            """.trimIndent(),
        )
    }
}
kotlin.sourceSets["main"].kotlin.srcDir(generateSecrets.map { secretsDir.get() })

// The Android app's lyric sources and parser, compiled as they are (see android/ and music/utils here).
val fromAndroid by tasks.registering(Sync::class) {
    from("../app/src/main/kotlin/com/lokotube") {
        include("kugou/**", "lrclib/**", "paxsenix/**", "music/betterlyrics/**")
        include("music/utils/YouTubeWebSession.kt", "music/utils/YouTubePlaylistEditor.kt")
        listOf(
            "LyricsProvider", "LyricsUtils", "LyricsEntry", "BetterLyricsProvider", "LrcLibLyricsProvider", "KuGouLyricsProvider",
            "PaxsenixLyricsProvider", "LyricsPlusProvider", "ZemerLyricsProvider", "YouTubeLyricsProvider", "YouTubeSubtitleLyricsProvider",
        ).forEach { include("music/lyrics/$it.kt") }
    }
    into(layout.buildDirectory.dir("generated/fromAndroid"))
}
kotlin.sourceSets["main"].kotlin.srcDir(fromAndroid)

val ktor = "3.6.0"
val ffmpegPresets = "1.5.14"

// FFmpeg's natives for the system being built on: jpackage only packages for the system it runs on.
val buildsOnMac = System.getProperty("os.name").startsWith("Mac", ignoreCase = true)
val buildsOnLinux = System.getProperty("os.name").startsWith("Linux", ignoreCase = true)
val buildsOnArm = System.getProperty("os.arch") == "aarch64"
val nativePlatform =
    providers.gradleProperty("lokotube.natives").orNull
        ?: when {
            buildsOnMac && buildsOnArm -> "macosx-arm64"
            buildsOnMac -> "macosx-x86_64"
            buildsOnLinux && buildsOnArm -> "linux-arm64"
            buildsOnLinux -> "linux-x86_64"
            else -> "windows-x86_64"
        }
val dbusJava = "5.1.1"

dependencies {
    implementation(
        when (nativePlatform) {
            "macosx-arm64" -> compose.desktop.macos_arm64
            "macosx-x86_64" -> compose.desktop.macos_x64
            "linux-x86_64" -> compose.desktop.linux_x64
            "linux-arm64" -> compose.desktop.linux_arm64
            else -> compose.desktop.currentOs
        },
    )
    implementation(compose.material3)
    implementation("dev.chrisbanes.haze:haze:2.0.1")
    implementation("dev.chrisbanes.haze:haze-blur:2.0.1")
    implementation("com.github.MetrolistGroup.innertubex:innertubex:v0.7.4")
    implementation("io.ktor:ktor-client-core:$ktor")
    implementation("io.ktor:ktor-client-okhttp:$ktor")
    implementation("io.ktor:ktor-client-content-negotiation:$ktor")
    implementation("io.ktor:ktor-serialization-kotlinx-json:$ktor")
    implementation("io.ktor:ktor-client-encoding:$ktor")
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.6.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    implementation("net.java.dev.jna:jna-platform:5.17.0")
    implementation("org.json:json:20250517")
    // Linux: the song in the desktop's media controls, and the media keys, over D-Bus (MPRIS).
    implementation("com.github.hypfvieh:dbus-java-core:$dbusJava")
    implementation("com.github.hypfvieh:dbus-java-transport-native-unixsocket:$dbusJava")
    implementation("org.slf4j:slf4j-nop:2.0.17")
    // Windows: System Media Transport Controls, so the song shows in the media flyout, the lock
    // screen and the Now Playing widget, and their buttons reach the player. Its native half ships
    // inside the jar (Windows only); Linux and the Mac never load it.
    implementation("io.github.selemba1000:JavaMediaTransportControls:0.0.3")

    // Audio decoding: FFmpeg, natives for this system only, from Maven Central.
    implementation("org.bytedeco:javacv:$ffmpegPresets") {
        listOf(
            "opencv", "openblas", "flycapture", "libdc1394", "libfreenect", "libfreenect2",
            "librealsense", "librealsense2", "videoinput", "artoolkitplus", "flandmark",
            "leptonica", "tesseract",
        ).forEach { exclude(group = "org.bytedeco", module = it) }
    }
    implementation("org.bytedeco:javacpp:$ffmpegPresets:$nativePlatform")
    implementation("org.bytedeco:ffmpeg:8.1.2-$ffmpegPresets:$nativePlatform")

    // UI tests run headless: ./gradlew -p desktop test
    testImplementation(compose.desktop.uiTestJUnit4)
    // A D-Bus of its own over TCP, so the MPRIS test runs on any system.
    testImplementation("com.github.hypfvieh:dbus-java-transport-tcp:$dbusJava")
}

// Everything under playback talks to YouTube for real (resolving, decoding, downloading). GitHub's
// runners share an IP that YouTube throttles, so those tests are opt-in instead of part of the suite:
//   ./gradlew -p desktop test -PliveTests
tasks.withType<Test>().configureEach {
    if (!project.hasProperty("liveTests")) exclude("**/playback/**")
}

compose.desktop {
    application {
        mainClass = "com.lokotube.desktop.MainKt"
        // The Mac's title bar and menus follow its light or dark appearance; Windows ignores these.
        jvmArgs += listOf("-Xmx512m", "-Dfile.encoding=UTF-8", "-Dapple.awt.application.appearance=system", "-Dapple.awt.application.name=LokoTube")
        // Linux: the window's class names it after the menu entry, so the dock shows LokoTube's icon (LinuxDesktop.kt).
        if (buildsOnLinux) jvmArgs += "--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED"
        nativeDistributions {
            // Each system builds its own: Windows the .msi and .exe, a Mac the .dmg, Linux the .deb
            // (and the AppImage, from the app folder: linux/make_appimage.sh).
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "LokoTube"
            // Bumped for every installer: Windows only upgrades to a higher version.
            packageVersion = appVersion
            vendor = "LokoTube"
            // On Windows this becomes LokoTube.exe's description, which Task Manager shows as the
            // app's name, so there it is "LokoTube"; the installer still says "Find your song"
            // (packageInstaller). On a Mac and Linux it is the package's and menu entry's comment.
            description = if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) "LokoTube" else "Find your song"
            licenseFile.set(project.file("../LICENSE"))
            modules(
                "java.instrument", "java.management", "java.naming", "java.net.http", "java.sql",
                "jdk.crypto.ec", "jdk.unsupported", "java.desktop",
                // D-Bus (Linux media controls) signs in to the bus with the user's id.
                "jdk.security.auth",
            )
            windows {
                iconFile.set(project.file("icon.ico"))
                menuGroup = "LokoTube"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                // Fixed, so a new version replaces the old one instead of installing beside it.
                upgradeUuid = "6f3b1c52-8a4e-4c1b-9d57-2e7c5a90b1d3"
            }
            macOS {
                iconFile.set(project.file("icon.icns"))
                bundleID = "app.lokotube.desktop"
                dockName = "LokoTube"
                appCategory = "public.app-category.music"
                // macOS jpackage rejects a version whose first number is zero ("0.1.0"): its
                // app-version is one to three integers and the first must be >= 1. The release
                // keeps the 0.1.X scheme elsewhere; the Mac bundle reports 1.0.0.
                packageVersion = "1.0.0"
                dmgPackageVersion = "1.0.0"
                minimumSystemVersion = "12.0"
            }
            linux {
                iconFile.set(project.file("src/main/resources/icon.png"))
                // The menu entry is lokotube-LokoTube.desktop; LinuxDesktop.WINDOW_CLASS must match it.
                packageName = "lokotube"
                packageVersion = appVersion
                debPackageVersion = appVersion
                debMaintainer = "LokoTube <lokotube@users.noreply.github.com>"
                menuGroup = "AudioVideo;Audio;Player"
                appCategory = "sound"
                shortcut = true
            }
        }
    }
}

// Windows: keep java.exe and javaw.exe in the bundled runtime. The installer runs the uninstall
// question with javaw.exe (UninstallMain.kt): through LokoTube.exe it would not wait for the answer.
// The setting is internal to the Compose plugin, hence the reflection.
if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) {
    tasks.withType<org.jetbrains.compose.desktop.application.tasks.AbstractJLinkTask>().configureEach {
        val strip = javaClass.methods.first { it.name.startsWith("getStripNativeCommands") && it.parameterCount == 0 }
        @Suppress("UNCHECKED_CAST")
        (strip.invoke(this) as Property<Boolean>).set(false)
    }
}

// The app's jars with another system's natives (-Plokotube.natives=macosx-arm64), for putting a Mac
// app together away from a Mac (mac/make_app.py). On a Mac itself, packageDmg is the way.
tasks.register<Sync>("stageAppJars") {
    from(tasks.named("jar"))
    from(configurations.named("runtimeClasspath"))
    into(layout.buildDirectory.dir("stage/$nativePlatform"))
}

// WiX 3.11 — jpackage's MSI builder on Windows. The runners don't ship it, so download and unzip it
// into build/wix311, which packageInstaller then puts on jpackage's PATH.
val wixUrl = "https://github.com/wixtoolset/wix3/releases/download/wix3112rtm/wix311-binaries.zip"
tasks.register("unzipWix") {
    val wixDir = layout.buildDirectory.dir("wix311")
    val zipFile = layout.buildDirectory.file("wix311-binaries.zip")
    inputs.property("wixUrl", wixUrl)
    outputs.dir(wixDir)
    doLast {
        val wix = wixDir.get().asFile
        val zip = zipFile.get().asFile
        if (wix.resolve("candle.exe").isFile) return@doLast
        wix.mkdirs()
        if (!zip.isFile) {
            URI(wixUrl).toURL().openStream().use { input ->
                zip.parentFile.mkdirs()
                zip.outputStream().use { output -> input.copyTo(output) }
            }
        }
        ZipFile(zip).use { archive ->
            archive.entries().asSequence().forEach { entry ->
                val target = File(wix, entry.name)
                if (entry.isDirectory) target.mkdirs()
                else {
                    target.parentFile.mkdirs()
                    archive.getInputStream(entry).use { input -> target.outputStream().use { input.copyTo(it) } }
                }
            }
        }
    }
}

// The installer: jpackage's own, from wix/main.wxs, with LokoTube's pictures and "Open LokoTube" at the end.
tasks.register<Exec>("packageInstaller") {
    dependsOn("createDistributable", "unzipWix")
    val output = layout.buildDirectory.dir("compose/binaries/main/msi").get().asFile
    val wix = layout.buildDirectory.dir("wix311").get().asFile
    val wixResources = project.file("wix")
    val tool = org.gradle.internal.jvm.Jvm.current().javaHome.resolve("bin/jpackage.exe")
    doFirst {
        output.mkdirs()
        output.listFiles().orEmpty().forEach { it.delete() }
        environment("PATH", wix.path + ";" + System.getenv("PATH"))
        environment("LOKOTUBE_WIX", wixResources.path)
    }
    commandLine(
        tool.path,
        "--type", "msi",
        "--dest", output.path,
        "--name", "LokoTube",
        "--app-image", layout.buildDirectory.dir("compose/binaries/main/app/LokoTube").get().asFile.path,
        "--app-version", appVersion,
        "--vendor", "LokoTube",
        "--description", "Find your song",
        "--license-file", project.file("../LICENSE").path,
        "--resource-dir", wixResources.path,
        "--win-per-user-install",
        "--win-menu",
        "--win-menu-group", "LokoTube",
        "--win-shortcut",
        "--win-dir-chooser",
        "--win-upgrade-uuid", "6f3b1c52-8a4e-4c1b-9d57-2e7c5a90b1d3",
    )
}