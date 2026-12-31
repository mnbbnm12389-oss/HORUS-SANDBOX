package com.example.storage

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry

/**
 * Thrown when an archive exceeds a configured resource/entry quota (NOT automatically proof
 * of corruption or tampering — callers should surface a clear reviewable limit verdict).
 */
class ZipLimitExceededException(message: String) : SecurityException(message)

/**
 * Thrown when an archive exhibits active structural attacks (Zip Slip path traversal,
 * duplicate/shadowed entry names, or extreme Zip Bomb compression ratios).
 */
class ZipSecurityViolationException(message: String) : SecurityException(message)

data class ArchiveExtractionLimits(
  val maxEntries: Int = 512,
  val maxSingleEntryBytes: Long = 256L * 1024 * 1024,
  val maxTotalExtractedBytes: Long = 512L * 1024 * 1024,
  val maxCompressionRatio: Double = 100.0,
  val maxTotalCompressedBytes: Long = 512L * 1024 * 1024,
  val rejectDuplicateEntries: Boolean = false,
) {
  companion object {
    /** Conservative limits for ordinary user/backup ZIP archives. */
    fun forStandardZip(): ArchiveExtractionLimits = ArchiveExtractionLimits(
      maxEntries = 512,
      maxSingleEntryBytes = 256L * 1024 * 1024,
      maxTotalExtractedBytes = 512L * 1024 * 1024,
      maxCompressionRatio = 100.0,
      maxTotalCompressedBytes = 512L * 1024 * 1024,
      rejectDuplicateEntries = true,
    )

    /**
     * Separate, realistic limits for inspecting real Android APKs (large apps with Compose,
     * Material icons, Kotlin stdlib, resources, and native libraries routinely have 1,500–15,000+
     * ZIP entries). Streaming inspection reads entries bounded without full extraction.
     */
    fun forApkInspection(): ArchiveExtractionLimits = ArchiveExtractionLimits(
      maxEntries = 20_000,
      maxSingleEntryBytes = 256L * 1024 * 1024,
      maxTotalExtractedBytes = 1024L * 1024 * 1024,
      maxCompressionRatio = 120.0,
      maxTotalCompressedBytes = 512L * 1024 * 1024,
      rejectDuplicateEntries = true,
    )

    /** Separate limits for outer Split APK bundles (.apks, .apkm, .xapk). */
    fun forSplitBundleInspection(): ArchiveExtractionLimits = ArchiveExtractionLimits(
      maxEntries = 1024,
      maxSingleEntryBytes = 512L * 1024 * 1024,
      maxTotalExtractedBytes = 2048L * 1024 * 1024,
      maxCompressionRatio = 100.0,
      maxTotalCompressedBytes = 1024L * 1024 * 1024,
      rejectDuplicateEntries = true,
    )
  }
}

object ZipSecurityGuards {

  private val windowsDrivePrefix = Regex("^[a-zA-Z]:")

  /**
   * Validates an archive entry name for unsafe paths without creating any File on disk.
   * Rejects absolute paths, null bytes, Windows drive prefixes, and `..` traversal segments.
   */
  fun validateSafeEntryName(entryName: String): String {
    require(entryName.isNotEmpty()) { "Blocked empty archive entry path" }
    val normalized = entryName.replace('\\', '/')
    require(!normalized.contains("\u0000")) {
      "Blocked null byte in archive entry path: $entryName"
    }
    require(!normalized.startsWith("/") && !windowsDrivePrefix.containsMatchIn(normalized)) {
      "Blocked unsafe absolute archive entry path: $entryName"
    }
    val segments = normalized.split('/')
    require(segments.none { it == ".." }) {
      "Blocked Zip Slip path traversal: $entryName"
    }
    val canonicalSegments = segments.filter { it.isNotEmpty() && it != "." }
    return if (canonicalSegments.isEmpty()) normalized else canonicalSegments.joinToString("/")
  }

  fun resolveSafeEntryTarget(destDir: File, entryName: String): File {
    val normalized = validateSafeEntryName(entryName)
    val canonicalRoot = destDir.canonicalFile
    val candidate = File(canonicalRoot, normalized).canonicalFile
    val rootPrefix = canonicalRoot.path.let { if (it.endsWith(File.separator)) it else "$it${File.separator}" }
    require(candidate.path.startsWith(rootPrefix)) {
      "Blocked Zip Slip path traversal: $entryName"
    }
    return candidate
  }

  fun copyEntryBounded(
    entry: ZipEntry,
    input: InputStream,
    output: OutputStream?,
    totalExtractedSoFar: Long,
    limits: ArchiveExtractionLimits,
  ): Long {
    val declaredSize = entry.size
    if (declaredSize > limits.maxSingleEntryBytes) {
      throw ZipLimitExceededException(
        "ZIP entry '${entry.name}' exceeds single-entry limit (${limits.maxSingleEntryBytes} bytes)",
      )
    }
    if (declaredSize > 0 && totalExtractedSoFar + declaredSize > limits.maxTotalExtractedBytes) {
      throw ZipLimitExceededException(
        "Archive exceeds total extraction quota (${limits.maxTotalExtractedBytes} bytes)",
      )
    }

    val buffer = ByteArray(16 * 1024)
    var entryBytes = 0L
    while (true) {
      val read = input.read(buffer)
      if (read < 0) break
      if (read == 0) continue
      entryBytes += read
      if (entryBytes > limits.maxSingleEntryBytes) {
        throw ZipLimitExceededException(
          "Oversized entry blocked at '${entry.name}' (> ${limits.maxSingleEntryBytes} bytes)",
        )
      }
      if (totalExtractedSoFar + entryBytes > limits.maxTotalExtractedBytes) {
        throw ZipLimitExceededException(
          "Total extracted quota exceeded (> ${limits.maxTotalExtractedBytes} bytes)",
        )
      }
      val compressedSize = entry.compressedSize
      if (compressedSize > 0L && entryBytes > 1024L * 1024L) {
        val ratio = entryBytes.toDouble() / compressedSize.toDouble()
        if (ratio > limits.maxCompressionRatio) {
          throw ZipSecurityViolationException(
            "Suspicious ZIP compression ratio (${String.format("%.1f", ratio)}x) blocked for '${entry.name}' (Zip Bomb protection)",
          )
        }
      }
      output?.write(buffer, 0, read)
    }
    return entryBytes
  }
}
