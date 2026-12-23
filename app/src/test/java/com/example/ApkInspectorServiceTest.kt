package com.example

import com.example.data.apk.ApkInspectorService
import com.example.data.computer.BotFileWorkspace
import com.example.domain.model.ApkInspectionReport
import com.example.domain.model.ApkSource
import com.example.domain.model.BinaryArtifactKind
import com.example.domain.model.ExtractedApkBinary
import com.example.domain.model.FileScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ApkInspectorServiceTest {

    @Test
    fun isZipMagicHeader_recognizesValidAndRejectsInvalidHeaders() {
        assertTrue(ApkInspectorService.isZipMagicHeader(byteArrayOf(0x50, 0x4B, 0x03, 0x04)))
        assertTrue(ApkInspectorService.isZipMagicHeader(byteArrayOf(0x50, 0x4B, 0x05, 0x06)))
        assertTrue(ApkInspectorService.isZipMagicHeader(byteArrayOf(0x50, 0x4B, 0x07, 0x08)))
        assertFalse(ApkInspectorService.isZipMagicHeader(byteArrayOf(0x7F, 0x45, 0x4C, 0x46))) // ELF
        assertFalse(ApkInspectorService.isZipMagicHeader(byteArrayOf(0x50, 0x4B)))
    }

    @Test
    fun countDexFiles_countsOnlyRootClassesDexEntries() {
        val entries = listOf(
            "AndroidManifest.xml",
            "classes.dex",
            "classes2.dex",
            "classes10.dex",
            "assets/classes3.dex",
            "classes_extra.dex"
        )
        assertEquals(3, ApkInspectorService.countDexFiles(entries))
    }

    @Test
    fun extractNativeAbis_andLibsSample_returnsSortedUniqueValues() {
        val entries = listOf(
            "lib/x86_64/libfoo.so",
            "lib/arm64-v8a/libfoo.so",
            "lib/arm64-v8a/libbar.so",
            "lib/armeabi-v7a/libbaz.so",
            "lib/arm64-v8a/readme.txt"
        )
        assertEquals(
            listOf("arm64-v8a", "armeabi-v7a", "x86_64"),
            ApkInspectorService.extractNativeAbis(entries)
        )
        assertEquals(
            listOf("libbar.so", "libbaz.so"),
            ApkInspectorService.extractNativeLibsSample(entries, limit = 2)
        )
    }

    @Test
    fun detectFrameworks_identifiesCommonCrossPlatformAndAndroidStacks() {
        val flutterEntries = listOf(
            "lib/arm64-v8a/libflutter.so",
            "assets/flutter_assets/kernel_blob.bin",
            "kotlin/kotlin.kotlin_builtins"
        )
        assertEquals(
            listOf("Flutter", "Kotlin"),
            ApkInspectorService.detectFrameworks(flutterEntries)
        )

        val rnEntries = listOf(
            "lib/arm64-v8a/libreactnativejni.so",
            "lib/arm64-v8a/libhermes.so",
            "assets/index.android.bundle"
        )
        assertEquals(
            listOf("React Native", "Hermes JS"),
            ApkInspectorService.detectFrameworks(rnEntries)
        )

        val unityComposeEntries = listOf(
            "lib/arm64-v8a/libunity.so",
            "lib/arm64-v8a/libil2cpp.so",
            "META-INF/androidx.compose.runtime_runtime.version"
        )
        assertEquals(
            listOf("Unity", "IL2CPP", "Jetpack Compose"),
            ApkInspectorService.detectFrameworks(unityComposeEntries)
        )
    }

    @Test
    fun formatByteSize_formatsAcrossUnits() {
        assertEquals("0 B", ApkInspectorService.formatByteSize(0L))
        assertEquals("512 B", ApkInspectorService.formatByteSize(512L))
        assertEquals("1.5 KB", ApkInspectorService.formatByteSize(1536L))
        assertEquals("2.0 MB", ApkInspectorService.formatByteSize(2L * 1024L * 1024L))
        assertEquals("1.0 GB", ApkInspectorService.formatByteSize(1024L * 1024L * 1024L))
    }

    @Test
    fun computeSha256Hex_formatsColonSeparatedUppercaseDigest() {
        val digest = ApkInspectorService.computeSha256Hex("abc".toByteArray(Charsets.UTF_8))
        assertTrue(digest.startsWith("BA:78:16:BF:8F:01:CF:EA"))
        assertEquals(32 * 2 + 31, digest.length)
    }

    @Test
    fun reportFormatters_includeMetadataAndCapPermissionList() {
        val permissions = (1..30).map { "android.permission.PERM_$it" }
        val report = ApkInspectionReport(
            source = ApkSource.INSTALLED_APP,
            displayName = "SampleApp",
            packageName = "com.sample.app",
            versionName = "2.1.0",
            versionCode = 210L,
            minSdk = 24,
            targetSdk = 36,
            apkSizeBytes = 12L * 1024L * 1024L,
            splitCount = 2,
            dexCount = 4,
            nativeAbis = listOf("arm64-v8a"),
            nativeLibsSample = listOf("libcrypto.so"),
            permissions = permissions,
            detectedFrameworks = listOf("Kotlin"),
            signingCertSha256 = "AA:BB:CC",
            componentsSummary = "5 activities, 1 services, 0 receivers, 1 providers",
            entryCount = 15000,
            isTruncated = true
        )

        assertEquals(
            "12.0 MB · 4 DEX · arm64-v8a · Kotlin",
            report.toShortSummary("12.0 MB")
        )
        val prompt = report.toPromptContext("12.0 MB")
        assertTrue(prompt.contains("TARGET APK STATIC METADATA (Installed App)"))
        assertTrue(prompt.contains("Package: com.sample.app"))
        assertTrue(prompt.contains("(+ 2 split APKs)"))
        assertTrue(prompt.contains("15000 (capped)"))
        assertTrue(prompt.contains("...and 5 more permissions."))
        assertTrue(prompt.contains("Signing Cert SHA-256: AA:BB:CC"))
    }

    @Test
    fun extractBinariesFromZip_extractsDexNativeLibsAndManifestIntoWorkspaceWithCap() {
        val tempDir = Files.createTempDirectory("apk_extract_test").toFile()
        try {
            val workspace = BotFileWorkspace(File(tempDir, "ws"))
            val zipFile = File(tempDir, "sample.apk")

            val dexHeader = byteArrayOf(0x64, 0x65, 0x78, 0x0A, 0x30, 0x33, 0x35, 0x00)
            val elfHeader = byteArrayOf(0x7F, 0x45, 0x4C, 0x46, 0x02, 0x01, 0x01, 0x00)
            val oversizedSo = ByteArray(256) { idx -> if (idx < elfHeader.size) elfHeader[idx] else 0x41 }

            ZipOutputStream(zipFile.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
                zos.write(byteArrayOf(0x03, 0x00, 0x08, 0x00))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("classes.dex"))
                zos.write(dexHeader)
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("lib/arm64-v8a/libnative.so"))
                zos.write(oversizedSo)
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("lib/x86/liblegacy.so"))
                zos.write(elfHeader)
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("res/raw/ignored.txt"))
                zos.write("ignore".toByteArray())
                zos.closeEntry()
            }

            val extracted = ApkInspectorService.extractBinariesFromZip(
                zipFile = zipFile,
                packageName = "com.example.target",
                workspace = workspace,
                threadId = "reverse-engineering",
                maxBytesPerFile = 64,
                maxFiles = 4
            )

            assertEquals(4, extracted.size)
            assertEquals("classes.dex", extracted[0].archivePath)
            assertEquals(BinaryArtifactKind.DEX, extracted[0].kind)
            assertFalse(extracted[0].isTruncated)

            // arm64-v8a must rank ahead of x86
            assertEquals("lib/arm64-v8a/libnative.so", extracted[1].archivePath)
            assertEquals(BinaryArtifactKind.NATIVE_SO, extracted[1].kind)
            assertTrue(extracted[1].isTruncated)
            assertEquals(64L, extracted[1].extractedBytes)

            assertEquals("lib/x86/liblegacy.so", extracted[2].archivePath)
            assertEquals("AndroidManifest.xml", extracted[3].archivePath)
            assertEquals(BinaryArtifactKind.MANIFEST, extracted[3].kind)

            val savedDex = workspace.readFileBytes(
                threadId = "reverse-engineering",
                relativePath = extracted[0].workspacePath,
                scope = FileScope.BOT
            )
            assertEquals(dexHeader.toList(), savedDex.toList())

            val report = ApkInspectionReport(
                source = ApkSource.SAF_FILE,
                displayName = "Target",
                packageName = "com.example.target",
                versionName = "1.0",
                versionCode = 1L,
                minSdk = 24,
                targetSdk = 36,
                apkSizeBytes = zipFile.length(),
                splitCount = 0,
                dexCount = 1,
                nativeAbis = listOf("arm64-v8a", "x86"),
                nativeLibsSample = listOf("libnative.so", "liblegacy.so"),
                permissions = emptyList(),
                detectedFrameworks = emptyList(),
                signingCertSha256 = null,
                componentsSummary = "1 activities",
                entryCount = 5,
                isTruncated = false,
                extractedBinaries = listOf(
                    ExtractedApkBinary(
                        archivePath = "classes.dex",
                        workspacePath = extracted[0].workspacePath,
                        kind = BinaryArtifactKind.DEX,
                        totalBytes = 8L,
                        extractedBytes = 8L,
                        isTruncated = false
                    )
                )
            )
            assertTrue(report.toShortSummary("1.0 KB").contains("1 extracted"))
            assertTrue(report.toPromptContext("1.0 KB").contains("Extracted Workspace Binaries"))
            assertTrue(report.toPromptContext("1.0 KB").contains(extracted[0].workspacePath))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
