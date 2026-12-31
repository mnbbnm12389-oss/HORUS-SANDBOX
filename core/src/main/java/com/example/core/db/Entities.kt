package com.example.core.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sandbox_apps")
data class SandboxAppEntity(
  @PrimaryKey val packageName: String,
  val displayName: String,
  val versionName: String,
  val versionCode: Long,
  val packageFormat: String,
  val installState: String,
  val isCloned: Boolean,
  val sha256Signature: String,
  val signerSubject: String,
  val signatureStatus: String,
  val minSdk: Int,
  val targetSdk: Int,
  val requestedPermissionsJson: String,
  val riskScore: Int,
  val splitCount: Int,
  val vaultPath: String,
  val sizeBytes: Long,
  val installedAt: Long,
  val updatedAt: Long,
)

@Entity(tableName = "security_events")
data class SecurityEventEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val timestamp: Long,
  val category: String,
  val severity: String,
  val packageName: String?,
  val title: String,
  val detail: String,
)

@Entity(tableName = "virtual_root_rules")
data class VirtualRootRuleEntity(
  @PrimaryKey val packageName: String,
  val appName: String,
  val policy: String,
  val grantedCount: Int,
  val deniedCount: Int,
  val lastRequestedAt: Long,
)

@Entity(tableName = "app_security_policies")
data class AppSecurityPolicyEntity(
  @PrimaryKey val packageName: String,
  val allowSharedFiles: Boolean,
  val networkPolicyHint: String,
  val blockBackgroundLaunch: Boolean,
  val updatedAt: Long,
)

@Entity(tableName = "backup_records")
data class BackupRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val fileName: String,
  val filePath: String,
  val createdAt: Long,
  val sizeBytes: Long,
  val itemCount: Int,
  val checksumSha256: String,
)
