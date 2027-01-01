package com.example.core.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.diagnostics.HorusStartupDiagnostics
import com.example.core.model.AppDisplayPreference
import com.example.core.model.DesktopOrientationPreference
import com.example.core.model.PreferredWindowMode
import com.example.core.model.SandboxSettingsState
import com.example.core.model.VirtualDisplayProfileState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.horusDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "horus_sandbox_prefs",
  corruptionHandler = HorusPreferencesRepository.createCorruptionHandler(),
)

class HorusPreferencesRepository(private val context: Context) {

  companion object {
    fun createCorruptionHandler(): ReplaceFileCorruptionHandler<Preferences> =
      ReplaceFileCorruptionHandler { emptyPreferences() }
  }

  private object Keys {
    val HOST_FILE_ACCESS = booleanPreferencesKey("host_file_access_enabled")
    val VIRTUAL_ROOT_MASTER = booleanPreferencesKey("virtual_root_master_enabled")
    val REQUIRE_TRUSTED_SIG = booleanPreferencesKey("require_trusted_signature")
    val CRYPTO_DELETION = booleanPreferencesKey("cryptographic_deletion_enabled")
    val AUTO_AUDIT_IMPORT = booleanPreferencesKey("auto_audit_on_import")
    val ALLOW_WORK_CROSS_SHARE = booleanPreferencesKey("allow_work_profile_cross_share")
    val APPROVED_HOST_TREE_URI = stringPreferencesKey("approved_host_tree_uri")
    val APP_LANGUAGE = stringPreferencesKey("app_language")

    // Virtual Desktop & Display Profile
    val DESKTOP_VIRTUAL_WIDTH_DP = intPreferencesKey("desktop_virtual_width_dp")
    val DESKTOP_VIRTUAL_HEIGHT_DP = intPreferencesKey("desktop_virtual_height_dp")
    val DESKTOP_DENSITY_SCALE = floatPreferencesKey("desktop_density_scale")
    val DESKTOP_ORIENTATION = stringPreferencesKey("desktop_orientation_pref")
    val DESKTOP_AUTO_MAX_COMPACT = booleanPreferencesKey("desktop_auto_max_compact")
    val DESKTOP_SHOW_GRID = booleanPreferencesKey("desktop_show_grid")
    val DESKTOP_PER_APP_PREFS_JSON = stringPreferencesKey("desktop_per_app_prefs_json")
  }

  private val safePrefsData: Flow<Preferences> = context.horusDataStore.data.catch { err ->
    HorusStartupDiagnostics.recordSubsystemFailure(context, "DataStore", err)
    emit(emptyPreferences())
  }

  val settingsFlow: Flow<SandboxSettingsState> = safePrefsData.map { prefs ->
    SandboxSettingsState(
      hostFileAccessEnabled = prefs[Keys.HOST_FILE_ACCESS] ?: false,
      virtualRootMasterEnabled = prefs[Keys.VIRTUAL_ROOT_MASTER] ?: false,
      requireTrustedSignatureForInstall = prefs[Keys.REQUIRE_TRUSTED_SIG] ?: true,
      cryptographicDeletionEnabled = prefs[Keys.CRYPTO_DELETION] ?: true,
      autoAuditOnImport = prefs[Keys.AUTO_AUDIT_IMPORT] ?: true,
      allowWorkProfileCrossShare = prefs[Keys.ALLOW_WORK_CROSS_SHARE] ?: false,
    )
  }

  val virtualDisplayProfileFlow: Flow<VirtualDisplayProfileState> = safePrefsData.map { prefs ->
    val orientation = runCatching {
      DesktopOrientationPreference.valueOf(prefs[Keys.DESKTOP_ORIENTATION] ?: DesktopOrientationPreference.AUTO.name)
    }.getOrDefault(DesktopOrientationPreference.AUTO)
    val perApp = parsePerAppPrefs(prefs[Keys.DESKTOP_PER_APP_PREFS_JSON])
    VirtualDisplayProfileState(
      virtualWidthDp = prefs[Keys.DESKTOP_VIRTUAL_WIDTH_DP] ?: 0,
      virtualHeightDp = prefs[Keys.DESKTOP_VIRTUAL_HEIGHT_DP] ?: 0,
      densityScale = (prefs[Keys.DESKTOP_DENSITY_SCALE] ?: 1.0f).coerceIn(0.75f, 1.5f),
      orientationPreference = orientation,
      autoMaximizeOnCompactPhone = prefs[Keys.DESKTOP_AUTO_MAX_COMPACT] ?: false,
      showDesktopGrid = prefs[Keys.DESKTOP_SHOW_GRID] ?: true,
      perAppPreferences = perApp,
    )
  }

  val approvedHostTreeUriFlow: Flow<String?> = safePrefsData.map { prefs ->
    prefs[Keys.APPROVED_HOST_TREE_URI]
  }

  val appLanguageFlow: Flow<String> = safePrefsData.map { prefs ->
    prefs[Keys.APP_LANGUAGE] ?: "ar"
  }

  suspend fun setAppLanguage(languageCode: String) {
    context.horusDataStore.edit { prefs ->
      prefs[Keys.APP_LANGUAGE] = languageCode
    }
  }

  suspend fun getSettingsSnapshot(): SandboxSettingsState = settingsFlow.first()

  suspend fun getVirtualDisplayProfileSnapshot(): VirtualDisplayProfileState = virtualDisplayProfileFlow.first()

  suspend fun setHostFileAccessEnabled(enabled: Boolean) {
    context.horusDataStore.edit { prefs ->
      prefs[Keys.HOST_FILE_ACCESS] = enabled
      if (!enabled) {
        prefs.remove(Keys.APPROVED_HOST_TREE_URI)
      }
    }
  }

  suspend fun setApprovedHostTreeUri(uri: String?) {
    context.horusDataStore.edit { prefs ->
      if (uri == null) {
        prefs.remove(Keys.APPROVED_HOST_TREE_URI)
      } else {
        prefs[Keys.APPROVED_HOST_TREE_URI] = uri
      }
    }
  }

  suspend fun setVirtualRootMasterEnabled(enabled: Boolean) {
    context.horusDataStore.edit { it[Keys.VIRTUAL_ROOT_MASTER] = enabled }
  }

  suspend fun setRequireTrustedSignature(required: Boolean) {
    context.horusDataStore.edit { it[Keys.REQUIRE_TRUSTED_SIG] = required }
  }

  suspend fun setCryptographicDeletionEnabled(enabled: Boolean) {
    context.horusDataStore.edit { it[Keys.CRYPTO_DELETION] = enabled }
  }

  suspend fun setAutoAuditOnImport(enabled: Boolean) {
    context.horusDataStore.edit { it[Keys.AUTO_AUDIT_IMPORT] = enabled }
  }

  suspend fun setAllowWorkProfileCrossShare(enabled: Boolean) {
    context.horusDataStore.edit { it[Keys.ALLOW_WORK_CROSS_SHARE] = enabled }
  }

  suspend fun updateVirtualDisplayProfile(
    virtualWidthDp: Int? = null,
    virtualHeightDp: Int? = null,
    densityScale: Float? = null,
    orientationPreference: DesktopOrientationPreference? = null,
    autoMaximizeOnCompactPhone: Boolean? = null,
    showDesktopGrid: Boolean? = null,
  ) {
    context.horusDataStore.edit { prefs ->
      virtualWidthDp?.let { prefs[Keys.DESKTOP_VIRTUAL_WIDTH_DP] = it.coerceAtLeast(0) }
      virtualHeightDp?.let { prefs[Keys.DESKTOP_VIRTUAL_HEIGHT_DP] = it.coerceAtLeast(0) }
      densityScale?.let { prefs[Keys.DESKTOP_DENSITY_SCALE] = it.coerceIn(0.75f, 1.5f) }
      orientationPreference?.let { prefs[Keys.DESKTOP_ORIENTATION] = it.name }
      autoMaximizeOnCompactPhone?.let { prefs[Keys.DESKTOP_AUTO_MAX_COMPACT] = it }
      showDesktopGrid?.let { prefs[Keys.DESKTOP_SHOW_GRID] = it }
    }
  }

  suspend fun setAppDisplayPreference(pref: AppDisplayPreference) {
    context.horusDataStore.edit { prefs ->
      val current = parsePerAppPrefs(prefs[Keys.DESKTOP_PER_APP_PREFS_JSON]).toMutableMap()
      current[pref.appId] = pref
      prefs[Keys.DESKTOP_PER_APP_PREFS_JSON] = serializePerAppPrefs(current)
    }
  }

  private fun parsePerAppPrefs(raw: String?): Map<String, AppDisplayPreference> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching {
      val root = JSONObject(raw)
      val out = linkedMapOf<String, AppDisplayPreference>()
      val keys = root.keys()
      while (keys.hasNext()) {
        val appId = keys.next()
        val obj = root.getJSONObject(appId)
        val mode = runCatching {
          PreferredWindowMode.valueOf(obj.optString("preferredMode", PreferredWindowMode.FLOATING.name))
        }.getOrDefault(PreferredWindowMode.FLOATING)
        out[appId] = AppDisplayPreference(
          appId = appId,
          preferredMode = mode,
          customWidthDp = obj.optInt("customWidthDp", 0),
          customHeightDp = obj.optInt("customHeightDp", 0),
          uiScale = obj.optDouble("uiScale", 1.0).toFloat().coerceIn(0.75f, 1.5f),
        )
      }
      out
    }.getOrDefault(emptyMap())
  }

  private fun serializePerAppPrefs(map: Map<String, AppDisplayPreference>): String {
    val root = JSONObject()
    map.forEach { (appId, pref) ->
      root.put(
        appId,
        JSONObject().apply {
          put("preferredMode", pref.preferredMode.name)
          put("customWidthDp", pref.customWidthDp)
          put("customHeightDp", pref.customHeightDp)
          put("uiScale", pref.uiScale.toDouble())
        },
      )
    }
    return root.toString()
  }
}
