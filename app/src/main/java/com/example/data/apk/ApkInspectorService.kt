package com.example.data.apk

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.example.data.computer.BotFileWorkspace
import com.example.domain.model.ApkInspectionReport
import com.example.domain.model.ApkSource
import com.example.domain.model.BinaryArtifactKind
import com.example.domain.model.ExtractedApkBinary
import com.example.domain.model.FileScope
import com.example.domain.model.InstalledAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

class ApkInspectorService(private val context: Context) {

    private val packageManager: PackageManager
        get() = context.packageManager

    suspend fun loadInstalledApps(includeSystemApps: Boolean): List<InstalledAppInfo> =
        withContext(Dispatchers.IO) {
            val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.queryIntentActivities(
                    launcherIntent,
                    PackageManager.ResolveInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.queryIntentActivities(launcherIntent, 0)
            }

            val seenPackages = HashSet<String>()
            val apps = mutableListOf<InstalledAppInfo>()
            for (resolveInfo in resolved) {
                val pkgName = resolveInfo.activityInfo?.packageName ?: continue
                if (!seenPackages.add(pkgName)) continue

                val pkgInfo = getPackageInfoCompat(pkgName, baseFlags = 0) ?: continue
                val appInfo = pkgInfo.applicationInfo ?: continue
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                if (isSystem && !includeSystemApps) continue

                val label = runCatching {
                    packageManager.getApplicationLabel(appInfo).toString().trim()
                }.getOrDefault(pkgName).ifBlank { pkgName }
                val sourceDir = appInfo.sourceDir.orEmpty()
                val sizeBytes = if (sourceDir.isNotBlank()) {
                    runCatching { File(sourceDir).length() }.getOrDefault(0L)
                } else {
                    0L
                }
                val splitCount = appInfo.splitSourceDirs?.size ?: 0

                apps.add(
                    InstalledAppInfo(
                        packageName = pkgName,
                        appLabel = label,
                        versionName = pkgInfo.versionName ?: "unknown",
                        versionCode = getVersionCodeCompat(pkgInfo),
                        sourceDir = sourceDir,
                        splitCount = splitCount,
                        apkSizeBytes = sizeBytes,
                        isSystemApp = isSystem
                    )
                )
            }

            apps.sortedBy { it.appLabel.lowercase(Locale.ROOT) }
        }

    suspend fun inspectInstalledApp(
        packageName: String,
        workspace: BotFileWorkspace? = null,
        threadId: String? = null
    ): ApkInspectionReport =
        withContext(Dispatchers.IO) {
            val flags = detailedPackageFlags()
            val pkgInfo = getPackageInfoCompat(packageName, flags)
                ?: throw IllegalArgumentException("Could not load metadata for $packageName")
            val appInfo = pkgInfo.applicationInfo
                ?: throw IllegalArgumentException("Application info missing for $packageName")
            val sourceDir = appInfo.sourceDir
                ?: throw IllegalArgumentException("Base APK path unavailable for $packageName")
            val apkFile = File(sourceDir)
            if (!apkFile.exists() || !apkFile.canRead()) {
                throw IllegalArgumentException("Base APK is not readable for $packageName")
            }

            val label = runCatching {
                packageManager.getApplicationLabel(appInfo).toString().trim()
            }.getOrDefault(packageName).ifBlank { packageName }

            val zipScan = scanZipFile(apkFile)
            val extracted = if (workspace != null && !threadId.isNullOrBlank()) {
                extractBinariesFromZip(
                    zipFile = apkFile,
                    packageName = pkgInfo.packageName ?: packageName,
                    workspace = workspace,
                    threadId = threadId
                )
            } else {
                emptyList()
            }
            buildReport(
                source = ApkSource.INSTALLED_APP,
                fallbackLabel = label,
                fallbackPackageName = packageName,
                pkgInfo = pkgInfo,
                apkSizeBytes = apkFile.length(),
                splitCount = appInfo.splitSourceDirs?.size ?: 0,
                zipScan = zipScan,
                extractedBinaries = extracted
            )
        }

    suspend fun inspectApkUri(
        uri: Uri,
        workspace: BotFileWorkspace? = null,
        threadId: String? = null
    ): ApkInspectionReport =
        withContext(Dispatchers.IO) {
            val metadata = queryUriMetadata(uri)
            val fallbackName = metadata.displayName ?: "selected.apk"
            val declaredSize = metadata.sizeBytes

            val resolver = context.contentResolver
            val tempFile = createSafeTempApkFile()
            try {
                if (declaredSize > MAX_TEMP_APK_BYTES) {
                    val zipScan = resolver.openInputStream(uri)?.use { raw ->
                        validateAndScanZipStream(raw)
                    } ?: throw IOException("Unable to open selected APK file.")
                    return@withContext buildStreamOnlyReport(
                        displayName = fallbackName,
                        apkSizeBytes = declaredSize,
                        zipScan = zipScan
                    )
                }

                val copiedBytes = resolver.openInputStream(uri)?.use { raw ->
                    copyStreamWithMagicCheck(raw, tempFile, MAX_TEMP_APK_BYTES)
                } ?: throw IOException("Unable to open selected APK file.")

                if (copiedBytes < 0L) {
                    // Exceeded temp file size cap; fall back to streaming metadata scan only.
                    tempFile.delete()
                    val zipScan = resolver.openInputStream(uri)?.use { raw ->
                        validateAndScanZipStream(raw)
                    } ?: throw IOException("Unable to re-open selected APK file.")
                    return@withContext buildStreamOnlyReport(
                        displayName = fallbackName,
                        apkSizeBytes = declaredSize.coerceAtLeast(0L),
                        zipScan = zipScan
                    )
                }

                val zipScan = scanZipFile(tempFile)
                if (!zipScan.hasAndroidManifest) {
                    throw IllegalArgumentException(
                        "Selected file is a ZIP archive, but does not contain AndroidManifest.xml."
                    )
                }

                val pkgInfo = getPackageArchiveInfoCompat(tempFile.absolutePath, detailedPackageFlags())
                val resolvedLabel = pkgInfo?.applicationInfo?.let { info ->
                    info.sourceDir = tempFile.absolutePath
                    info.publicSourceDir = tempFile.absolutePath
                    runCatching {
                        packageManager.getApplicationLabel(info).toString().trim()
                    }.getOrNull()
                }?.takeIf { it.isNotBlank() } ?: fallbackName.removeSuffix(".apk")

                val resolvedPkg = pkgInfo?.packageName?.takeIf { it.isNotBlank() }
                    ?: fallbackName.removeSuffix(".apk")
                val extracted = if (workspace != null && !threadId.isNullOrBlank()) {
                    extractBinariesFromZip(
                        zipFile = tempFile,
                        packageName = resolvedPkg,
                        workspace = workspace,
                        threadId = threadId
                    )
                } else {
                    emptyList()
                }

                buildReport(
                    source = ApkSource.SAF_FILE,
                    fallbackLabel = resolvedLabel,
                    fallbackPackageName = fallbackName,
                    pkgInfo = pkgInfo,
                    apkSizeBytes = copiedBytes,
                    splitCount = 0,
                    zipScan = zipScan,
                    extractedBinaries = extracted
                )
            } finally {
                if (tempFile.exists()) {
                    tempFile.delete()
                }
            }
        }

    private fun createSafeTempApkFile(): File {
        val inspectDir = File(context.cacheDir, "apk_inspect").apply { mkdirs() }
        // Clean up any stale files from previous aborted inspections.
        inspectDir.listFiles()?.forEach { stale ->
            if (stale.isFile) stale.delete()
        }
        return File.createTempFile("target_", ".apk", inspectDir)
    }

    private fun copyStreamWithMagicCheck(
        input: InputStream,
        destination: File,
        maxBytes: Long
    ): Long {
        val buffered = BufferedInputStream(input)
        buffered.mark(MAGIC_HEADER_LENGTH)
        val header = ByteArray(MAGIC_HEADER_LENGTH)
        val readHeader = buffered.read(header)
        if (readHeader < MAGIC_HEADER_LENGTH || !isZipMagicHeader(header)) {
            throw IllegalArgumentException("Selected file is not a valid APK or ZIP archive.")
        }
        buffered.reset()

        var total = 0L
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        FileOutputStream(destination).use { out ->
            while (true) {
                val read = buffered.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    return -1L
                }
                out.write(buffer, 0, read)
            }
        }
        return total
    }

    private fun scanZipFile(file: File): ZipScanResult {
        val entries = mutableListOf<String>()
        var hasManifest = false
        var truncated = false
        ZipFile(file).use { zip ->
            val enumEntries = zip.entries()
            while (enumEntries.hasMoreElements()) {
                val entry = enumEntries.nextElement()
                if (entries.size >= MAX_ZIP_ENTRIES) {
                    truncated = true
                    break
                }
                val name = entry.name
                if (name == "AndroidManifest.xml") hasManifest = true
                entries.add(name)
            }
        }
        return ZipScanResult(entries, hasManifest, truncated)
    }

    private fun validateAndScanZipStream(raw: InputStream): ZipScanResult {
        val buffered = BufferedInputStream(raw)
        buffered.mark(MAGIC_HEADER_LENGTH)
        val header = ByteArray(MAGIC_HEADER_LENGTH)
        val readHeader = buffered.read(header)
        if (readHeader < MAGIC_HEADER_LENGTH || !isZipMagicHeader(header)) {
            throw IllegalArgumentException("Selected file is not a valid APK or ZIP archive.")
        }
        buffered.reset()

        val entries = mutableListOf<String>()
        var hasManifest = false
        var truncated = false
        ZipInputStream(buffered).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entries.size >= MAX_ZIP_ENTRIES) {
                    truncated = true
                    zis.closeEntry()
                    break
                }
                val name = entry.name
                if (name == "AndroidManifest.xml") hasManifest = true
                entries.add(name)
                zis.closeEntry()
            }
        }
        if (!hasManifest) {
            throw IllegalArgumentException(
                "Selected file is a ZIP archive, but does not contain AndroidManifest.xml."
            )
        }
        return ZipScanResult(entries, hasAndroidManifest = true, truncated = truncated)
    }

    private fun buildStreamOnlyReport(
        displayName: String,
        apkSizeBytes: Long,
        zipScan: ZipScanResult
    ): ApkInspectionReport = ApkInspectionReport(
        source = ApkSource.SAF_FILE,
        displayName = displayName.removeSuffix(".apk"),
        packageName = "unknown (stream-only scan > 250 MB)",
        versionName = "unknown",
        versionCode = 0L,
        minSdk = null,
        targetSdk = null,
        apkSizeBytes = apkSizeBytes,
        splitCount = 0,
        dexCount = countDexFiles(zipScan.entryNames),
        nativeAbis = extractNativeAbis(zipScan.entryNames),
        nativeLibsSample = extractNativeLibsSample(zipScan.entryNames),
        permissions = emptyList(),
        detectedFrameworks = detectFrameworks(zipScan.entryNames),
        signingCertSha256 = null,
        componentsSummary = "Skipped manifest parsing due to file size cap",
        entryCount = zipScan.entryNames.size,
        isTruncated = zipScan.truncated
    )

    private fun buildReport(
        source: ApkSource,
        fallbackLabel: String,
        fallbackPackageName: String,
        pkgInfo: PackageInfo?,
        apkSizeBytes: Long,
        splitCount: Int,
        zipScan: ZipScanResult,
        extractedBinaries: List<ExtractedApkBinary> = emptyList()
    ): ApkInspectionReport {
        val appInfo = pkgInfo?.applicationInfo
        val permissions = pkgInfo?.requestedPermissions?.toList()?.sorted().orEmpty()
        val activities = pkgInfo?.activities?.size ?: 0
        val services = pkgInfo?.services?.size ?: 0
        val receivers = pkgInfo?.receivers?.size ?: 0
        val providers = pkgInfo?.providers?.size ?: 0
        val componentsSummary =
            "$activities activities, $services services, $receivers receivers, $providers providers"

        val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            appInfo?.minSdkVersion
        } else {
            null
        }
        val targetSdk = appInfo?.targetSdkVersion

        return ApkInspectionReport(
            source = source,
            displayName = fallbackLabel,
            packageName = pkgInfo?.packageName ?: fallbackPackageName,
            versionName = pkgInfo?.versionName ?: "unknown",
            versionCode = pkgInfo?.let { getVersionCodeCompat(it) } ?: 0L,
            minSdk = minSdk,
            targetSdk = targetSdk,
            apkSizeBytes = apkSizeBytes,
            splitCount = splitCount,
            dexCount = countDexFiles(zipScan.entryNames),
            nativeAbis = extractNativeAbis(zipScan.entryNames),
            nativeLibsSample = extractNativeLibsSample(zipScan.entryNames),
            permissions = permissions,
            detectedFrameworks = detectFrameworks(zipScan.entryNames),
            signingCertSha256 = pkgInfo?.let { extractSigningCertSha256(it) },
            componentsSummary = componentsSummary,
            entryCount = zipScan.entryNames.size,
            isTruncated = zipScan.truncated,
            extractedBinaries = extractedBinaries
        )
    }

    private fun queryUriMetadata(uri: Uri): UriMetadata {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use UriMetadata(null, -1L)
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                val name = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) cursor.getString(nameIdx) else null
                val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else -1L
                UriMetadata(name, size)
            } ?: UriMetadata(null, -1L)
        }.getOrDefault(UriMetadata(null, -1L))
    }

    private fun detailedPackageFlags(): Int {
        var flags = PackageManager.GET_PERMISSIONS or
            PackageManager.GET_ACTIVITIES or
            PackageManager.GET_SERVICES or
            PackageManager.GET_RECEIVERS or
            PackageManager.GET_PROVIDERS
        flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            flags or PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            flags or PackageManager.GET_SIGNATURES
        }
        return flags
    }

    private fun getPackageInfoCompat(packageName: String, baseFlags: Int): PackageInfo? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(baseFlags.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, baseFlags)
            }
        }.getOrNull()
    }

    private fun getPackageArchiveInfoCompat(archivePath: String, baseFlags: Int): PackageInfo? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageArchiveInfo(
                    archivePath,
                    PackageManager.PackageInfoFlags.of(baseFlags.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageArchiveInfo(archivePath, baseFlags)
            }
        }.getOrNull()
    }

    private fun getVersionCodeCompat(pkgInfo: PackageInfo): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.versionCode.toLong()
        }
    }

    private fun extractSigningCertSha256(pkgInfo: PackageInfo): String? {
        val signatureBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo ?: return null
            val signers = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
            signers?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.signatures?.firstOrNull()?.toByteArray()
        } ?: return null
        return computeSha256Hex(signatureBytes)
    }

    private data class UriMetadata(val displayName: String?, val sizeBytes: Long)
    private data class ZipScanResult(
        val entryNames: List<String>,
        val hasAndroidManifest: Boolean,
        val truncated: Boolean
    )

    companion object {
        private const val MAGIC_HEADER_LENGTH = 4
        private const val COPY_BUFFER_BYTES = 16 * 1024
        const val MAX_ZIP_ENTRIES = 15_000
        const val MAX_TEMP_APK_BYTES = 250L * 1024L * 1024L
        const val MAX_EXTRACT_BYTES_PER_BINARY = 1024 * 1024 // 1 MB head slice per binary
        const val MAX_EXTRACTED_BINARIES = 16

        private val DEX_REGEX = Regex("^classes\\d*\\.dex$")
        private val ABI_PRIORITY = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

        fun extractBinariesFromZip(
            zipFile: File,
            packageName: String,
            workspace: BotFileWorkspace,
            threadId: String,
            maxBytesPerFile: Int = MAX_EXTRACT_BYTES_PER_BINARY,
            maxFiles: Int = MAX_EXTRACTED_BINARIES
        ): List<ExtractedApkBinary> {
            val safePkgDir = packageName
                .lowercase(Locale.US)
                .replace(Regex("[^a-z0-9._-]"), "_")
                .trim('_')
                .ifBlank { "apk_target" }
                .take(48)

            val extracted = mutableListOf<ExtractedApkBinary>()
            ZipFile(zipFile).use { zip ->
                val candidates = mutableListOf<Pair<Int, String>>()
                val entries = zip.entries()
                var scanned = 0
                while (entries.hasMoreElements() && scanned < MAX_ZIP_ENTRIES) {
                    scanned++
                    val name = entries.nextElement().name
                    when {
                        DEX_REGEX.matches(name) -> {
                            val dexIdx = name.removePrefix("classes").removeSuffix(".dex").toIntOrNull() ?: 1
                            candidates.add(dexIdx to name)
                        }
                        name.startsWith("lib/") && name.endsWith(".so") -> {
                            val parts = name.split('/')
                            val abi = parts.getOrNull(1).orEmpty()
                            val abiRank = ABI_PRIORITY.indexOf(abi).let { if (it >= 0) it else ABI_PRIORITY.size }
                            candidates.add((100 + abiRank) to name)
                        }
                        name == "AndroidManifest.xml" -> {
                            candidates.add(500 to name)
                        }
                    }
                }

                val ordered = candidates
                    .sortedWith(compareBy<Pair<Int, String>> { it.first }.thenBy { it.second })
                    .map { it.second }
                    .distinct()
                    .take(maxFiles)

                for (entryName in ordered) {
                    val entry = zip.getEntry(entryName) ?: continue
                    if (entry.isDirectory) continue
                    val kind = when {
                        DEX_REGEX.matches(entryName) -> BinaryArtifactKind.DEX
                        entryName.endsWith(".so") -> BinaryArtifactKind.NATIVE_SO
                        else -> BinaryArtifactKind.MANIFEST
                    }

                    val buffer = ByteArrayOutputStream()
                    var totalRead = 0L
                    var truncated = false
                    zip.getInputStream(entry).use { input ->
                        val chunk = ByteArray(COPY_BUFFER_BYTES)
                        while (true) {
                            val read = input.read(chunk)
                            if (read <= 0) break
                            totalRead += read
                            val remaining = maxBytesPerFile - buffer.size()
                            if (remaining > 0) {
                                val toWrite = minOf(read, remaining)
                                buffer.write(chunk, 0, toWrite)
                                if (toWrite < read) truncated = true
                            } else {
                                truncated = true
                                break
                            }
                        }
                    }

                    val totalSize = if (entry.size > 0L) maxOf(entry.size, totalRead) else totalRead
                    val bytes = buffer.toByteArray()
                    val workspacePath = "apk/$safePkgDir/$entryName"
                    runCatching {
                        workspace.writeFileBytes(
                            threadId = threadId,
                            relativePath = workspacePath,
                            bytes = bytes,
                            scope = FileScope.BOT
                        )
                    }.onSuccess { saved ->
                        extracted.add(
                            ExtractedApkBinary(
                                archivePath = entryName,
                                workspacePath = saved.relativePath,
                                kind = kind,
                                totalBytes = totalSize,
                                extractedBytes = bytes.size.toLong(),
                                isTruncated = truncated || totalSize > bytes.size.toLong()
                            )
                        )
                    }
                }
            }
            return extracted
        }

        fun isZipMagicHeader(header: ByteArray): Boolean {
            if (header.size < 4) return false
            val b0 = header[0].toInt() and 0xFF
            val b1 = header[1].toInt() and 0xFF
            val b2 = header[2].toInt() and 0xFF
            val b3 = header[3].toInt() and 0xFF
            return b0 == 0x50 && b1 == 0x4B && (
                (b2 == 0x03 && b3 == 0x04) ||
                    (b2 == 0x05 && b3 == 0x06) ||
                    (b2 == 0x07 && b3 == 0x08)
                )
        }

        fun countDexFiles(entryNames: Collection<String>): Int =
            entryNames.count { DEX_REGEX.matches(it) }

        fun extractNativeAbis(entryNames: Collection<String>): List<String> {
            val abis = sortedSetOf<String>()
            for (name in entryNames) {
                if (name.startsWith("lib/") && name.endsWith(".so")) {
                    val parts = name.split('/')
                    if (parts.size >= 3 && parts[1].isNotBlank()) {
                        abis.add(parts[1])
                    }
                }
            }
            return abis.toList()
        }

        fun extractNativeLibsSample(
            entryNames: Collection<String>,
            limit: Int = 12
        ): List<String> {
            val libs = sortedSetOf<String>()
            for (name in entryNames) {
                if (name.startsWith("lib/") && name.endsWith(".so")) {
                    val fileName = name.substringAfterLast('/')
                    if (fileName.isNotBlank()) libs.add(fileName)
                }
            }
            return libs.take(limit)
        }

        fun detectFrameworks(entryNames: Collection<String>): List<String> {
            val detected = linkedSetOf<String>()
            var hasKotlin = false
            var hasCompose = false
            var hasFlutter = false
            var hasReactNative = false
            var hasHermes = false
            var hasUnity = false
            var hasIl2Cpp = false
            var hasXamarin = false
            var hasCordova = false

            for (name in entryNames) {
                when {
                    name.endsWith("libflutter.so") || name.contains("flutter_assets/") -> hasFlutter = true
                    name.endsWith("libreactnativejni.so") || name == "assets/index.android.bundle" -> hasReactNative = true
                    name.endsWith("libhermes.so") -> hasHermes = true
                    name.endsWith("libunity.so") -> hasUnity = true
                    name.endsWith("libil2cpp.so") -> hasIl2Cpp = true
                    name.endsWith("libmonodroid.so") || name.startsWith("assemblies/") -> hasXamarin = true
                    name.startsWith("assets/www/cordova") -> hasCordova = true
                    name.startsWith("kotlin/") || name.endsWith(".kotlin_builtins") -> hasKotlin = true
                    name.contains("META-INF/androidx.compose") -> hasCompose = true
                }
            }

            if (hasFlutter) detected.add("Flutter")
            if (hasReactNative) detected.add("React Native")
            if (hasHermes) detected.add("Hermes JS")
            if (hasUnity) detected.add("Unity")
            if (hasIl2Cpp) detected.add("IL2CPP")
            if (hasXamarin) detected.add("Xamarin/.NET")
            if (hasCordova) detected.add("Cordova/WebView")
            if (hasCompose) detected.add("Jetpack Compose")
            if (hasKotlin) detected.add("Kotlin")
            return detected.toList()
        }

        fun formatByteSize(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            val units = arrayOf("B", "KB", "MB", "GB")
            var value = bytes.toDouble()
            var unitIndex = 0
            while (value >= 1024.0 && unitIndex < units.lastIndex) {
                value /= 1024.0
                unitIndex++
            }
            return if (unitIndex == 0) {
                "${bytes} B"
            } else {
                String.format(Locale.US, "%.1f %s", value, units[unitIndex])
            }
        }

        fun computeSha256Hex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            return digest.joinToString(":") { String.format(Locale.US, "%02X", it) }
        }
    }
}
