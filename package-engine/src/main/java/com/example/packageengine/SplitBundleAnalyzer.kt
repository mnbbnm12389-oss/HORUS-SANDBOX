package com.example.packageengine

import android.os.Build
import com.example.core.model.SplitKind
import com.example.core.model.SplitPartInfo
import com.example.storage.ArchiveExtractionLimits
import com.example.storage.ZipSecurityGuards
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipInputStream

data class SplitBundleAnalysis(
  val parts: List<SplitPartInfo>,
  val baseApkFile: File?,
  val compatibleSplitFiles: List<File>,
  val incompatibleAbiSplits: List<SplitPartInfo>,
  val allNativeAbis: List<String>,
  val matchedHostAbi: String?,
  val isAbiCompatible: Boolean,
  val hasMissingBaseApk: Boolean,
  val rejectionReasons: List<String>,
)

/**
 * Classifies APK/Split APK bundles (base, ABI, language, density, feature),
 * scans embedded native library .so directories without executing them,
 * and evaluates host ABI compatibility against Build.SUPPORTED_ABIS.
 */
object SplitBundleAnalyzer {
  private val knownAbis = setOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86", "armeabi", "mips", "mips64")
  private val densityQualifiers = setOf("ldpi", "mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi", "tvdpi", "anydpi", "nodpi")
  private val languageRegex = Regex("^[a-z]{2}(_[a-z]{2})?$")

  fun analyze(
    apkFiles: List<File>,
    hostSupportedAbis: List<String> = Build.SUPPORTED_ABIS?.toList().orEmpty().ifEmpty { listOf("arm64-v8a") },
    scanLimits: ArchiveExtractionLimits = ArchiveExtractionLimits.forApkInspection(),
  ): SplitBundleAnalysis {
    val parts = mutableListOf<SplitPartInfo>()
    val allAbis = linkedSetOf<String>()
    var baseApk: File? = null
    val compatibleFiles = mutableListOf<File>()
    val incompatibleAbiSplits = mutableListOf<SplitPartInfo>()
    val rejections = mutableListOf<String>()

    for (apk in apkFiles) {
      if (!apk.exists() || !apk.isFile) continue
      val nativeAbis = scanNativeAbis(apk, scanLimits)
      allAbis += nativeAbis

      val (kind, qualifier) = classifySplit(apk.name, nativeAbis)
      val abiCompatible = when {
        kind == SplitKind.ABI -> qualifier in hostSupportedAbis
        nativeAbis.isNotEmpty() -> nativeAbis.any { it in hostSupportedAbis }
        else -> true
      }

      val info = SplitPartInfo(
        fileName = apk.name,
        kind = kind,
        qualifier = qualifier,
        sizeBytes = apk.length(),
        isCompatibleWithHost = abiCompatible,
        nativeAbis = nativeAbis,
      )
      parts += info

      if (kind == SplitKind.BASE && baseApk == null) {
        baseApk = apk
      }
      if (abiCompatible) {
        compatibleFiles += apk
      } else if (kind == SplitKind.ABI) {
        incompatibleAbiSplits += info
      }
    }

    // Fallback base selection if filename was non-standard and not a config split
    if (baseApk == null) {
      baseApk = apkFiles.firstOrNull { f ->
        val (k, _) = classifySplit(f.name, emptyList())
        k == SplitKind.UNKNOWN || k == SplitKind.FEATURE
      }
    }

    val matchedHostAbi = hostSupportedAbis.firstOrNull { it in allAbis }
    val hasNativeCode = allAbis.isNotEmpty()
    val isAbiCompatible = !hasNativeCode || matchedHostAbi != null
    val hasMissingBase = baseApk == null

    if (hasMissingBase) {
      rejections += "Incomplete package: base.apk is missing from the bundle."
    }
    if (hasNativeCode && !isAbiCompatible) {
      rejections += "Incompatible native ABI: package provides ${allAbis.joinToString(", ")} but host supports ${hostSupportedAbis.joinToString(", ")}."
    }

    return SplitBundleAnalysis(
      parts = parts,
      baseApkFile = baseApk,
      compatibleSplitFiles = compatibleFiles,
      incompatibleAbiSplits = incompatibleAbiSplits,
      allNativeAbis = allAbis.toList(),
      matchedHostAbi = matchedHostAbi,
      isAbiCompatible = isAbiCompatible,
      hasMissingBaseApk = hasMissingBase,
      rejectionReasons = rejections,
    )
  }

  fun classifySplit(fileName: String, embeddedAbis: List<String>): Pair<SplitKind, String> {
    val lower = fileName.lowercase().removeSuffix(".apk")
    if (lower == "base" || lower == "base-master") {
      return SplitKind.BASE to "base"
    }
    // Extract qualifier from split_config.<qual>, config.<qual>, or split.<qual>
    val qualifier = when {
      lower.startsWith("split_config.") -> lower.removePrefix("split_config.")
      lower.startsWith("config.") -> lower.removePrefix("config.")
      lower.contains(".config.") -> lower.substringAfterLast(".config.")
      else -> lower
    }
    val normalizedAbi = qualifier.replace('-', '_')
    val matchingAbi = knownAbis.firstOrNull {
      it == qualifier || it.replace('-', '_') == normalizedAbi
    }
    return when {
      matchingAbi != null -> SplitKind.ABI to matchingAbi
      qualifier in densityQualifiers -> SplitKind.DENSITY to qualifier
      languageRegex.matches(qualifier) -> SplitKind.LANGUAGE to qualifier
      lower.startsWith("split_") && !lower.startsWith("split_config.") -> SplitKind.FEATURE to lower.removePrefix("split_")
      lower.contains("feature") -> SplitKind.FEATURE to qualifier
      embeddedAbis.isNotEmpty() && !lower.contains("base") -> SplitKind.ABI to embeddedAbis.first()
      else -> SplitKind.UNKNOWN to qualifier
    }
  }

  fun scanNativeAbis(
    apkFile: File,
    limits: ArchiveExtractionLimits = ArchiveExtractionLimits.forApkInspection(),
  ): List<String> {
    val abis = linkedSetOf<String>()
    runCatching {
      var entries = 0
      ZipInputStream(BufferedInputStream(FileInputStream(apkFile))).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
          entries++
          if (entries > limits.maxEntries) break
          val normalized = runCatching { ZipSecurityGuards.validateSafeEntryName(entry.name) }.getOrNull()
          if (normalized != null && !entry.isDirectory && normalized.startsWith("lib/") && normalized.endsWith(".so")) {
            val segments = normalized.split('/')
            if (segments.size >= 3 && segments[1] in knownAbis) {
              abis += segments[1]
            }
          }
          zis.closeEntry()
          entry = zis.nextEntry
        }
      }
    }
    return abis.toList()
  }
}
