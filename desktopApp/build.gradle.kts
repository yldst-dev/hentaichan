import org.gradle.internal.os.OperatingSystem
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

fun resolveGitHubSlugFromOrigin(rootDir: java.io.File): String {
    return runCatching {
        val process = ProcessBuilder("git", "remote", "get-url", "origin")
            .directory(rootDir)
            .redirectErrorStream(true)
            .start()
        val raw = process.inputStream.bufferedReader().use { it.readText() }.trim()
        if (process.waitFor() != 0 || raw.isEmpty()) return ""
        val regex = Regex("""github\.com[:/]([^/\s]+/[^/\s]+?)(?:\.git)?$""")
        regex.find(raw)?.groupValues?.getOrNull(1).orEmpty()
    }.getOrDefault("")
}

fun resolveUpdateFeedUrl(project: org.gradle.api.Project): String {
    val explicit = (project.findProperty("updateFeedUrl") as String?)?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?: System.getenv("UPDATE_FEED_URL")?.trim()?.takeIf { it.isNotEmpty() }
    if (explicit != null) return explicit

    val repoSlug = System.getenv("GITHUB_REPOSITORY")?.trim()?.takeIf { it.isNotEmpty() }
        ?: resolveGitHubSlugFromOrigin(project.rootDir)
        .takeIf { it.isNotEmpty() }
        ?: "yldst-dev/hentaichan"
    return "https://api.github.com/repos/$repoSlug/releases/latest"
}

val resolvedUpdateFeedUrl = resolveUpdateFeedUrl(project)

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.compose.mp.runtime)
    implementation(libs.compose.mp.foundation)
    implementation(libs.compose.mp.ui)
    implementation(libs.compose.mp.material3)
    implementation(libs.compose.mp.material3.window.size)
    implementation(libs.compose.mp.material.icons.extended)
    implementation(compose.desktop.common)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.filekit.dialogs)

    testImplementation(libs.junit)
}

compose.desktop {
    application {
        mainClass = "com.hentaichan.desktop.MainKt"

        val currentOs = OperatingSystem.current()
        val baseJvmArgs = mutableListOf(
            "-Dhentaichan.appVersion=1.7.3",
            "-Dhentaichan.appVersionCode=11",
            "-Dskiko.vsync.enabled=true",
            "-Dskiko.vsync.framelimit.fallback.enabled=false",
            "-Dskiko.swing.frame.pacing=true",
            "-Dcompose.scrolling.smooth.enabled=true",
        )
        if (currentOs.isMacOsX) {
            baseJvmArgs.addAll(
                listOf(
                    "-Dskiko.renderApi=METAL",
                    "-Dskiko.buffering=TRIPLE",
                    "-Dskiko.rendering.macos.metalSynchronousLiveResize=true",
                    "-Dskiko.rendering.macos.waitForPreviousFrameVsyncOnRedrawImmediately=true",
                    "-Dsun.java2d.metal=true",
                ),
            )
        } else if (currentOs.isWindows) {
            baseJvmArgs.addAll(
                listOf(
                    "-Dskiko.renderApi=DIRECT3D",
                    "-Dskiko.buffering=TRIPLE",
                    "-Dskiko.rendering.windows.direct3DSynchronousLiveResize=true",
                    "-Dskiko.rendering.windows.waitForFrameVsyncOnRedrawImmediately=true",
                    "-Dsun.java2d.d3d=true",
                ),
            )
        }
        if (resolvedUpdateFeedUrl.isNotBlank()) {
            baseJvmArgs.add("-Dhentaichan.updateFeedUrl=$resolvedUpdateFeedUrl")
        }
        jvmArgs(*baseJvmArgs.toTypedArray())

        buildTypes.release.proguard {
            isEnabled.set(false)
        }

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi)
            packageName = "HentaiChan"
            packageVersion = "1.7.3"
            description = "HentaiChan Desktop Manga Viewer"
            copyright = "HentaiChan"

            modules(
                "java.desktop",
                "java.instrument",
                "java.logging",
                "java.management",
                "java.naming",
                "java.net.http",
                "java.sql",
                "jdk.charsets",
                "jdk.crypto.ec",
                "jdk.localedata",
                "jdk.unsupported",
            )

            macOS {
                bundleID = "com.hentaichan.desktop"
                dockName = "HentaiChan"
                iconFile.set(project.file("src/main/resources/icon.icns"))
                appCategory = "public.app-category.entertainment"
            }

            windows {
                iconFile.set(project.file("src/main/resources/icon.ico"))
                menuGroup = "HentaiChan"
                shortcut = true
                perUserInstall = true
                dirChooser = true
                upgradeUuid = "9B7E4A6D-2C81-4E5F-A3D0-71F6E8C2B409"
            }
        }
    }
}
