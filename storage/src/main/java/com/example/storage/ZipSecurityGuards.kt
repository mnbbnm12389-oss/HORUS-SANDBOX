package com.example.storage

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry

data class ArchiveExtractionLimits(
  val maxEntries: Int = 512,
  val maxSingleEntryBytes: Long = 256L * 1024 * 1024,
  val maxTotalExtractedBytes: Long = 512L * 1024 * 1024,
  val maxCompressionRatio: Double = 100.0,
)

object ZipSecurityGuards {

  fun resolveSafeEntryTarget(destDir: File, entryName: String): File {
    val normalized = entryName.replace('\\', '/')
    require(!normalized.startsWith("/") && !normalized.contains("\u0000")) {
      "Blocked unsafe archive entry path: $entryName"
    }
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
      throw SecurityException("ZIP entry '${entry.name}' exceeds single-entry extraction limit (${limits.maxSingleEntryBytes} bytes)")
    }
    if (declaredSize > 0 && totalExtractedSoFar + declaredSize > limits.maxTotalExtractedBytes) {
      throw SecurityException("Archive exceeds total extraction quota (${limits.maxTotalExtractedBytes} bytes)")
    }

    val buffer = ByteArray(16 * 1024)
    var entryBytes = 0L
    while (true) {
      val read = input.read(buffer)
      if (read < 0) break
      if (read == 0) continue
      entryBytes += read
      if (entryBytes > limits.maxSingleEntryBytes) {
        throw SecurityException("ZIP bomb / oversized entry blocked at '${entry.name}' (> ${limits.maxSingleEntryBytes} bytes)")
      }
      if (totalExtractedSoFar + entryBytes > limits.maxTotalExtractedBytes) {
        throw SecurityException("ZIP bomb / total extracted quota exceeded (> ${limits.maxTotalExtractedBytes} bytes)")
      }
      val compressedSize = entry.compressedSize
      if (compressedSize > 0L && entryBytes > 1024L * 1024L) {
        val ratio = entryBytes.toDouble() / compressedSize.toDouble()
        if (ratio > limits.maxCompressionRatio) {
          throw SecurityException("Suspicious ZIP compression ratio (${String.format("%.1f", ratio)}x) blocked for '${entry.name}'")
        }
      }
      output?.write(buffer, 0, read)
    }
    return entryBytes
  }
}
