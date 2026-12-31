package com.example.packageengine

import com.example.core.model.InspectionVerdict
import com.example.core.model.PackageFormat
import com.example.core.model.SignatureTrustStatus

data class PackageInspectionReport(
  val fileName: String,
  val format: PackageFormat,
  val packageName: String,
  val displayName: String,
  val versionName: String,
  val versionCode: Long,
  val minSdk: Int,
  val targetSdk: Int,
  val requestedPermissions: List<String>,
  val sensitivePermissions: List<String>,
  val activitiesCount: Int,
  val servicesCount: Int,
  val receiversCount: Int,
  val splitApks: List<String>,
  val obbFiles: List<String>,
  val archiveSha256: String,
  val signingSha256: String,
  val signerSubject: String,
  val signatureStatus: SignatureTrustStatus,
  val riskScore: Int,
  val riskFindings: List<String>,
  val stagedVaultPath: String,
  val sizeBytes: Long,
  val inspectionVerdict: InspectionVerdict = InspectionVerdict.VALID_NEEDS_REVIEW,
  val archiveEntryCount: Int = 0,
  val archiveEntryLimit: Int = 0,
  val archiveTotalUncompressedBytes: Long = 0L,
  val rejectionReason: String? = null,
  val disclaimer: String =
    "Static APK metadata & signature inspection only; this is not a guarantee against zero-day or runtime malware.",
  val splitParts: List<com.example.core.model.SplitPartInfo> = emptyList(),
  val nativeAbis: List<String> = emptyList(),
  val matchedHostAbi: String? = null,
  val obbExtractedPaths: List<String> = emptyList(),
  val providersCount: Int = 0,
)
