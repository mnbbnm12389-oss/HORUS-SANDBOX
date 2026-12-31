package com.example.sandboxprofile

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.example.core.model.CloneEnvironmentPaths
import java.io.File

/**
 * Isolated Android ContextWrapper scoped strictly to a single cloned application's compartment:
 *   HORUS_SANDBOX/Applications/[PackageName]/
 *
 * Ensures code hosted inside HORUS's separate-process clone container (:horus_clone_runtime)
 * receives isolated filesDir, cacheDir, obbDir, custom dir(), and namespaced SharedPreferences
 * without touching host app storage or another clone's compartment.
 */
class CloneEnvironmentContext(
  base: Context,
  val clonePackageName: String,
  val environmentPaths: CloneEnvironmentPaths,
) : ContextWrapper(base) {

  private val dataDirFile = File(environmentPaths.dataDirPath).apply { mkdirs() }
  private val cacheDirFile = File(environmentPaths.cacheDirPath).apply { mkdirs() }
  private val obbDirFile = File(environmentPaths.obbDirPath).apply { mkdirs() }
  private val prefsDirFile = File(dataDirFile, "shared_prefs").apply { mkdirs() }

  override fun getFilesDir(): File = dataDirFile

  override fun getCacheDir(): File = cacheDirFile

  override fun getCodeCacheDir(): File = File(cacheDirFile, "code_cache").apply { mkdirs() }

  override fun getObbDir(): File = obbDirFile

  override fun getDir(name: String, mode: Int): File {
    val safeName = name.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "dir" }
    return File(dataDirFile, "app_$safeName").apply { mkdirs() }
  }

  override fun getDataDir(): File = dataDirFile

  override fun getNoBackupFilesDir(): File = File(dataDirFile, "no_backup").apply { mkdirs() }

  override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences {
    val safeName = (name ?: "default").replace(Regex("[^a-zA-Z0-9._-]"), "_")
    val isolatedPrefsName = "horus_clone_${clonePackageName}_$safeName"
    return super.getSharedPreferences(isolatedPrefsName, Context.MODE_PRIVATE)
  }

  override fun getDatabasePath(name: String?): File {
    val safeName = (name ?: "clone.db").replace(Regex("[^a-zA-Z0-9._-]"), "_")
    return File(File(dataDirFile, "databases").apply { mkdirs() }, safeName)
  }

  override fun getExternalFilesDir(type: String?): File {
    val safeType = type?.replace(Regex("[^a-zA-Z0-9._-]"), "_")?.takeIf { it.isNotBlank() }
    return if (safeType != null) {
      File(File(dataDirFile, "external").apply { mkdirs() }, safeType).apply { mkdirs() }
    } else {
      File(dataDirFile, "external").apply { mkdirs() }
    }
  }

  override fun getExternalCacheDir(): File = File(cacheDirFile, "external").apply { mkdirs() }

  /**
   * Resolves a file inside this clone's isolated Data/ folder and rejects attempts
   * to escape into another clone or host directories.
   */
  fun resolveIsolatedDataFile(relativeName: String): File {
    val baseCanonical = dataDirFile.canonicalFile
    val target = File(baseCanonical, relativeName).canonicalFile
    val prefix = baseCanonical.path.let { if (it.endsWith(File.separator)) it else "$it${File.separator}" }
    require(target.path.startsWith(prefix)) {
      "Blocked cross-clone or path traversal access for $clonePackageName: $relativeName"
    }
    target.parentFile?.mkdirs()
    return target
  }

  fun prefsFolderPath(): String = prefsDirFile.absolutePath
}
