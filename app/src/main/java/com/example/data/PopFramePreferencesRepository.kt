package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppPairConfig
import com.example.model.BuiltInPresets
import com.example.model.LaunchMode
import com.example.model.NormalizedBounds
import com.example.model.PairLayoutMode
import com.example.model.ThemePreference
import com.example.model.WindowPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.popFrameDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "popframe_settings"
)

data class PopFrameSettings(
    val activePresetId: String = BuiltInPresets.all.first().id,
    val defaultBounds: NormalizedBounds = BuiltInPresets.all.first().bounds,
    val defaultLaunchMode: LaunchMode = LaunchMode.FREEFORM,
    val pinnedPackages: Set<String> = emptySet(),
    val perAppBounds: Map<String, NormalizedBounds> = emptyMap(),
    val customPresets: List<WindowPreset> = emptyList(),
    val savedPairs: List<AppPairConfig> = emptyList(),
    val themePreference: ThemePreference = ThemePreference.DARK,
    val floatingBubbleEnabled: Boolean = true,
    val useShizukuPopupForApps: Boolean = true
)

class PopFramePreferencesRepository(private val context: Context) {

    private object Keys {
        val ACTIVE_PRESET_ID = stringPreferencesKey("active_preset_id")
        val DEFAULT_BOUNDS_JSON = stringPreferencesKey("default_bounds_json")
        val DEFAULT_LAUNCH_MODE = stringPreferencesKey("default_launch_mode")
        val PINNED_PACKAGES = stringSetPreferencesKey("pinned_packages")
        val PER_APP_BOUNDS_JSON = stringPreferencesKey("per_app_bounds_json")
        val CUSTOM_PRESETS_JSON = stringPreferencesKey("custom_presets_json")
        val SAVED_PAIRS_JSON = stringPreferencesKey("saved_pairs_json")
        val THEME_PREFERENCE = stringPreferencesKey("theme_preference")
        val FLOATING_BUBBLE_ENABLED = booleanPreferencesKey("floating_bubble_enabled")
        val USE_SHIZUKU_POPUP = booleanPreferencesKey("use_shizuku_popup")
    }

    val settingsFlow: Flow<PopFrameSettings> = context.popFrameDataStore.data.map { prefs ->
        val activePresetId = prefs[Keys.ACTIVE_PRESET_ID] ?: BuiltInPresets.all.first().id
        val defaultBounds = parseBounds(prefs[Keys.DEFAULT_BOUNDS_JSON])
            ?: BuiltInPresets.findById(activePresetId)?.bounds
            ?: NormalizedBounds.DEFAULT_CENTER_POPUP
        val launchMode = prefs[Keys.DEFAULT_LAUNCH_MODE]?.let {
            runCatching { LaunchMode.valueOf(it) }.getOrNull()
        } ?: LaunchMode.FREEFORM
        val themePref = prefs[Keys.THEME_PREFERENCE]?.let {
            runCatching { ThemePreference.valueOf(it) }.getOrNull()
        } ?: ThemePreference.DARK

        PopFrameSettings(
            activePresetId = activePresetId,
            defaultBounds = defaultBounds,
            defaultLaunchMode = launchMode,
            pinnedPackages = prefs[Keys.PINNED_PACKAGES] ?: emptySet(),
            perAppBounds = parsePerAppBounds(prefs[Keys.PER_APP_BOUNDS_JSON]),
            customPresets = parseCustomPresets(prefs[Keys.CUSTOM_PRESETS_JSON]),
            savedPairs = parseAppPairs(prefs[Keys.SAVED_PAIRS_JSON]),
            themePreference = themePref,
            floatingBubbleEnabled = prefs[Keys.FLOATING_BUBBLE_ENABLED] ?: true,
            useShizukuPopupForApps = prefs[Keys.USE_SHIZUKU_POPUP] ?: true
        )
    }

    suspend fun selectPreset(preset: WindowPreset) {
        context.popFrameDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_PRESET_ID] = preset.id
            prefs[Keys.DEFAULT_BOUNDS_JSON] = encodeBounds(preset.bounds.sanitized())
        }
    }

    suspend fun updateDefaultBounds(bounds: NormalizedBounds) {
        val clean = bounds.sanitized()
        context.popFrameDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_PRESET_ID] = "custom_active"
            prefs[Keys.DEFAULT_BOUNDS_JSON] = encodeBounds(clean)
        }
    }

    suspend fun setDefaultLaunchMode(mode: LaunchMode) {
        context.popFrameDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_LAUNCH_MODE] = mode.name
        }
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        context.popFrameDataStore.edit { prefs ->
            prefs[Keys.THEME_PREFERENCE] = theme.name
        }
    }

    suspend fun setFloatingBubbleEnabled(enabled: Boolean) {
        context.popFrameDataStore.edit { prefs ->
            prefs[Keys.FLOATING_BUBBLE_ENABLED] = enabled
        }
    }

    suspend fun setUseShizukuPopupForApps(enabled: Boolean) {
        context.popFrameDataStore.edit { prefs ->
            prefs[Keys.USE_SHIZUKU_POPUP] = enabled
        }
    }

    suspend fun togglePinnedPackage(packageName: String) {
        context.popFrameDataStore.edit { prefs ->
            val current = prefs[Keys.PINNED_PACKAGES] ?: emptySet()
            prefs[Keys.PINNED_PACKAGES] = if (packageName in current) {
                current - packageName
            } else {
                current + packageName
            }
        }
    }

    suspend fun setAppCustomBounds(packageName: String, bounds: NormalizedBounds?) {
        context.popFrameDataStore.edit { prefs ->
            val current = parsePerAppBounds(prefs[Keys.PER_APP_BOUNDS_JSON]).toMutableMap()
            if (bounds == null) {
                current.remove(packageName)
            } else {
                current[packageName] = bounds.sanitized()
            }
            prefs[Keys.PER_APP_BOUNDS_JSON] = encodePerAppBounds(current)
        }
    }

    suspend fun addCustomPreset(name: String, bounds: NormalizedBounds) {
        val cleanName = name.trim().ifEmpty { "Custom Frame" }
        val newPreset = WindowPreset(
            id = "custom_${System.currentTimeMillis()}",
            name = cleanName,
            subtitle = "${(bounds.widthFraction * 100).toInt()}% × ${(bounds.heightFraction * 100).toInt()}%",
            bounds = bounds.sanitized(),
            isBuiltIn = false
        )
        context.popFrameDataStore.edit { prefs ->
            val existing = parseCustomPresets(prefs[Keys.CUSTOM_PRESETS_JSON]).toMutableList()
            existing.add(0, newPreset)
            prefs[Keys.CUSTOM_PRESETS_JSON] = encodeCustomPresets(existing)
            prefs[Keys.ACTIVE_PRESET_ID] = newPreset.id
            prefs[Keys.DEFAULT_BOUNDS_JSON] = encodeBounds(newPreset.bounds)
        }
    }

    suspend fun deleteCustomPreset(presetId: String) {
        context.popFrameDataStore.edit { prefs ->
            val existing = parseCustomPresets(prefs[Keys.CUSTOM_PRESETS_JSON])
                .filterNot { it.id == presetId }
            prefs[Keys.CUSTOM_PRESETS_JSON] = encodeCustomPresets(existing)
            if (prefs[Keys.ACTIVE_PRESET_ID] == presetId) {
                val fallback = BuiltInPresets.all.first()
                prefs[Keys.ACTIVE_PRESET_ID] = fallback.id
                prefs[Keys.DEFAULT_BOUNDS_JSON] = encodeBounds(fallback.bounds)
            }
        }
    }

    suspend fun addAppPair(pair: AppPairConfig) {
        context.popFrameDataStore.edit { prefs ->
            val existing = parseAppPairs(prefs[Keys.SAVED_PAIRS_JSON]).toMutableList()
            existing.add(0, pair)
            prefs[Keys.SAVED_PAIRS_JSON] = encodeAppPairs(existing)
        }
    }

    suspend fun deleteAppPair(pairId: String) {
        context.popFrameDataStore.edit { prefs ->
            val existing = parseAppPairs(prefs[Keys.SAVED_PAIRS_JSON])
                .filterNot { it.id == pairId }
            prefs[Keys.SAVED_PAIRS_JSON] = encodeAppPairs(existing)
        }
    }

    private fun encodeBounds(bounds: NormalizedBounds): String = JSONObject().apply {
        put("l", bounds.left.toDouble())
        put("t", bounds.top.toDouble())
        put("r", bounds.right.toDouble())
        put("b", bounds.bottom.toDouble())
    }.toString()

    private fun parseBounds(raw: String?): NormalizedBounds? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(raw)
            NormalizedBounds(
                left = obj.getDouble("l").toFloat(),
                top = obj.getDouble("t").toFloat(),
                right = obj.getDouble("r").toFloat(),
                bottom = obj.getDouble("b").toFloat()
            ).sanitized()
        }.getOrNull()
    }

    private fun encodePerAppBounds(map: Map<String, NormalizedBounds>): String {
        val root = JSONObject()
        map.forEach { (pkg, b) ->
            root.put(pkg, JSONObject().apply {
                put("l", b.left.toDouble())
                put("t", b.top.toDouble())
                put("r", b.right.toDouble())
                put("b", b.bottom.toDouble())
            })
        }
        return root.toString()
    }

    private fun parsePerAppBounds(raw: String?): Map<String, NormalizedBounds> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val result = mutableMapOf<String, NormalizedBounds>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val pkg = keys.next()
                val obj = root.getJSONObject(pkg)
                result[pkg] = NormalizedBounds(
                    left = obj.getDouble("l").toFloat(),
                    top = obj.getDouble("t").toFloat(),
                    right = obj.getDouble("r").toFloat(),
                    bottom = obj.getDouble("b").toFloat()
                ).sanitized()
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun encodeCustomPresets(presets: List<WindowPreset>): String {
        val arr = JSONArray()
        presets.forEach { preset ->
            arr.put(JSONObject().apply {
                put("id", preset.id)
                put("name", preset.name)
                put("subtitle", preset.subtitle)
                put("l", preset.bounds.left.toDouble())
                put("t", preset.bounds.top.toDouble())
                put("r", preset.bounds.right.toDouble())
                put("b", preset.bounds.bottom.toDouble())
            })
        }
        return arr.toString()
    }

    private fun parseCustomPresets(raw: String?): List<WindowPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                WindowPreset(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    subtitle = obj.optString("subtitle", "Custom layout"),
                    bounds = NormalizedBounds(
                        left = obj.getDouble("l").toFloat(),
                        top = obj.getDouble("t").toFloat(),
                        right = obj.getDouble("r").toFloat(),
                        bottom = obj.getDouble("b").toFloat()
                    ).sanitized(),
                    isBuiltIn = false
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeAppPairs(pairs: List<AppPairConfig>): String {
        val arr = JSONArray()
        pairs.forEach { pair ->
            arr.put(JSONObject().apply {
                put("id", pair.id)
                put("name", pair.name)
                put("primary", pair.primaryPackage)
                put("secondary", pair.secondaryPackage)
                put("layout", pair.layoutMode.name)
            })
        }
        return arr.toString()
    }

    private fun parseAppPairs(raw: String?): List<AppPairConfig> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                val layout = runCatching {
                    PairLayoutMode.valueOf(obj.getString("layout"))
                }.getOrDefault(PairLayoutMode.TOP_BOTTOM)
                AppPairConfig(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    primaryPackage = obj.getString("primary"),
                    secondaryPackage = obj.getString("secondary"),
                    layoutMode = layout
                )
            }
        }.getOrDefault(emptyList())
    }
}
