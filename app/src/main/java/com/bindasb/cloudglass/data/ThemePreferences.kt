package com.bindasb.cloudglass.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "bindas_files_settings")

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED")
}

enum class ExpressivePalette(
    val label: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val tertiaryHex: Long
) {
    AURORA("Aurora Cyan", 0xFF38BDF8, 0xFFEC4899, 0xFF8B5CF6),
    SAKURA("Sakura Rose", 0xFFF43F5E, 0xFFA855F7, 0xFF38BDF8),
    EMERALD("Emerald Glow", 0xFF10B981, 0xFF06B6D4, 0xFF6366F1),
    SOLAR("Solar Amber", 0xFFF59E0B, 0xFFEF4444, 0xFFEC4899),
    COSMIC("Cosmic Indigo", 0xFF6366F1, 0xFF38BDF8, 0xFF14B8A6)
}

data class AppearanceSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useMonetDynamicColor: Boolean = true,
    val palette: ExpressivePalette = ExpressivePalette.AURORA,
    val glassIntensity: Float = 0.72f,     // 0.35f..1.0f
    val cornerRadiusDp: Int = 26,          // 16..34 dp
    val defaultGridView: Boolean = false,
    val showHiddenFiles: Boolean = false,
    val expressiveAnimations: Boolean = true,
    val useRecycleBin: Boolean = true,
    val rootExplorerEnabled: Boolean = false,
    val dualPaneSplitDefault: Boolean = false,
    val foldersFirst: Boolean = true
)

object ThemePreferences {
    private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
    private val KEY_MONET = booleanPreferencesKey("use_monet")
    private val KEY_PALETTE = stringPreferencesKey("palette")
    private val KEY_GLASS = floatPreferencesKey("glass_intensity")
    private val KEY_CORNER = intPreferencesKey("corner_radius")
    private val KEY_GRID = booleanPreferencesKey("default_grid")
    private val KEY_HIDDEN = booleanPreferencesKey("show_hidden")
    private val KEY_ANIM = booleanPreferencesKey("expressive_anim")
    private val KEY_TRASH = booleanPreferencesKey("use_recycle_bin")
    private val KEY_ROOT = booleanPreferencesKey("root_explorer")
    private val KEY_SPLIT = booleanPreferencesKey("dual_pane_split")
    private val KEY_FOLDERS_FIRST = booleanPreferencesKey("folders_first")

    fun observe(context: Context): Flow<AppearanceSettings> =
        context.settingsDataStore.data.map { p ->
            AppearanceSettings(
                themeMode = runCatching { ThemeMode.valueOf(p[KEY_THEME_MODE] ?: ThemeMode.SYSTEM.name) }
                    .getOrDefault(ThemeMode.SYSTEM),
                useMonetDynamicColor = p[KEY_MONET] ?: true,
                palette = runCatching { ExpressivePalette.valueOf(p[KEY_PALETTE] ?: ExpressivePalette.AURORA.name) }
                    .getOrDefault(ExpressivePalette.AURORA),
                glassIntensity = (p[KEY_GLASS] ?: 0.72f).coerceIn(0.35f, 1.0f),
                cornerRadiusDp = (p[KEY_CORNER] ?: 26).coerceIn(16, 34),
                defaultGridView = p[KEY_GRID] ?: false,
                showHiddenFiles = p[KEY_HIDDEN] ?: false,
                expressiveAnimations = p[KEY_ANIM] ?: true,
                useRecycleBin = p[KEY_TRASH] ?: true,
                rootExplorerEnabled = p[KEY_ROOT] ?: false,
                dualPaneSplitDefault = p[KEY_SPLIT] ?: false,
                foldersFirst = p[KEY_FOLDERS_FIRST] ?: true
            )
        }

    suspend fun update(context: Context, transform: (AppearanceSettings) -> AppearanceSettings) {
        context.settingsDataStore.edit { p ->
            val current = AppearanceSettings(
                themeMode = runCatching { ThemeMode.valueOf(p[KEY_THEME_MODE] ?: ThemeMode.SYSTEM.name) }.getOrDefault(ThemeMode.SYSTEM),
                useMonetDynamicColor = p[KEY_MONET] ?: true,
                palette = runCatching { ExpressivePalette.valueOf(p[KEY_PALETTE] ?: ExpressivePalette.AURORA.name) }.getOrDefault(ExpressivePalette.AURORA),
                glassIntensity = p[KEY_GLASS] ?: 0.72f,
                cornerRadiusDp = p[KEY_CORNER] ?: 26,
                defaultGridView = p[KEY_GRID] ?: false,
                showHiddenFiles = p[KEY_HIDDEN] ?: false,
                expressiveAnimations = p[KEY_ANIM] ?: true,
                useRecycleBin = p[KEY_TRASH] ?: true,
                rootExplorerEnabled = p[KEY_ROOT] ?: false,
                dualPaneSplitDefault = p[KEY_SPLIT] ?: false,
                foldersFirst = p[KEY_FOLDERS_FIRST] ?: true
            )
            val next = transform(current)
            p[KEY_THEME_MODE] = next.themeMode.name
            p[KEY_MONET] = next.useMonetDynamicColor
            p[KEY_PALETTE] = next.palette.name
            p[KEY_GLASS] = next.glassIntensity
            p[KEY_CORNER] = next.cornerRadiusDp
            p[KEY_GRID] = next.defaultGridView
            p[KEY_HIDDEN] = next.showHiddenFiles
            p[KEY_ANIM] = next.expressiveAnimations
            p[KEY_TRASH] = next.useRecycleBin
            p[KEY_ROOT] = next.rootExplorerEnabled
            p[KEY_SPLIT] = next.dualPaneSplitDefault
            p[KEY_FOLDERS_FIRST] = next.foldersFirst
        }
    }
}
