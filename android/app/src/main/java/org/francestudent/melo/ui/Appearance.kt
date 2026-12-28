package org.francestudent.melo.ui

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.content.pm.PackageManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.content.edit
import coil3.imageLoader
import java.util.Calendar

/**
 * Appearance preferences of the app, persisted under `appearance.*` in their own file.
 * Same behaviour as the iOS `AppearanceSettings`: original theme or custom theme in use,
 * light/dark mode, accent, player background, cover corners, list density, mini player,
 * haptics, moving backdrops, app icon and automatic theme by hour.
 */
object Appearance {
    private var appContext: Context? = null
    private var preferences: SharedPreferences? = null
    private var initialized = false
    private var cachedLook: ThemeLook? = null

    /** Bumped on every visible change: reading it in a getter subscribes composables. */
    var version by mutableIntStateOf(0)
        private set

    var skin by mutableStateOf(AppSkin.Vinyl)
        private set

    /** Custom or signature theme in use, null with an original one. */
    var customTheme by mutableStateOf<CustomTheme?>(null)
        private set

    /** Theme shown instead of the one in use while the editor previews a draft. */
    var previewTheme by mutableStateOf<CustomTheme?>(null)
        private set

    /** Themes made or received by the user. */
    var customThemes by mutableStateOf<List<CustomTheme>>(emptyList())
        private set

    private var _theme by mutableStateOf(AppTheme.System)
    val theme get() = _theme

    private var _accent by mutableStateOf(AccentChoice.Theme)
    val accent get() = _accent

    private var _playerBackground by mutableStateOf(PlayerBackgroundStyle.Theme)
    val playerBackground get() = _playerBackground

    private var _artworkCorners by mutableStateOf(ArtworkCornerStyle.Theme)
    val artworkCorners get() = _artworkCorners

    private var _listDensity by mutableStateOf(ListDensity.Comfortable)
    val listDensity get() = _listDensity

    private var _miniPlayerStyle by mutableStateOf(MiniPlayerStyle.Floating)
    val miniPlayerStyle get() = _miniPlayerStyle

    private var _hapticsEnabled by mutableStateOf(true)
    val hapticsEnabled get() = _hapticsEnabled

    private var _movingBackdrops by mutableStateOf(true)
    val movingBackdrops get() = _movingBackdrops

    private var _iconFollowsTheme by mutableStateOf(true)
    val iconFollowsTheme get() = _iconFollowsTheme

    var appIcon by mutableStateOf(AppIconChoice.Melon)
        private set

    private var _autoThemeEnabled by mutableStateOf(false)
    val autoThemeEnabled get() = _autoThemeEnabled

    private var _daySkin by mutableStateOf(AppSkin.Vinyl)
    val daySkin get() = _daySkin

    private var _nightSkin by mutableStateOf(AppSkin.Arcade)
    val nightSkin get() = _nightSkin

    private var _dayStart by mutableIntStateOf(7)
    val dayStart get() = _dayStart

    private var _nightStart by mutableIntStateOf(20)
    val nightStart get() = _nightStart

    /** Dominant color of the current track's artwork (not persisted). */
    private var _artworkColor by mutableStateOf<Color?>(null)
    val artworkColor get() = _artworkColor

    private var _systemDark by mutableStateOf(true)
    val systemDark get() = _systemDark

    private const val KEY_SKIN = "appearance.skin"
    private const val KEY_CUSTOM_ID = "appearance.customThemeID"
    private const val KEY_CUSTOM_THEMES = "appearance.customThemes"
    private const val KEY_THEME = "appearance.theme"
    private const val KEY_ACCENT = "appearance.accent"
    private const val KEY_PLAYER_BG = "appearance.playerBackground"
    private const val KEY_CORNERS = "appearance.artworkCorners"
    private const val KEY_DENSITY = "appearance.listDensity"
    private const val KEY_MINI = "appearance.miniPlayerStyle"
    private const val KEY_HAPTICS = "appearance.haptics"
    private const val KEY_MOVING = "appearance.movingBackdrops"
    private const val KEY_ICON_FOLLOWS = "appearance.iconFollowsTheme"
    private const val KEY_ICON = "appearance.appIcon"
    private const val KEY_AUTO_ENABLED = "appearance.autoTheme.enabled"
    private const val KEY_AUTO_DAY_SKIN = "appearance.autoTheme.daySkin"
    private const val KEY_AUTO_NIGHT_SKIN = "appearance.autoTheme.nightSkin"
    private const val KEY_AUTO_DAY_START = "appearance.autoTheme.dayStart"
    private const val KEY_AUTO_NIGHT_START = "appearance.autoTheme.nightStart"
    private const val KEY_AUTO_LAST = "autoTheme.lastApplied"

    private fun touch() {
        cachedLook = null
        version += 1
    }

    fun init(context: Context) {
        if (initialized) return
        val app = context.applicationContext
        appContext = app
        val prefs = app.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        preferences = prefs
        _systemDark = (app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val storedSkin = AppSkin.fromId(prefs.getString(KEY_SKIN, null))
        skin = storedSkin ?: AppSkin.Vinyl
        if (storedSkin == null) prefs.edit { putString(KEY_SKIN, AppSkin.Vinyl.id) }
        customThemes = ThemeJson.decodeArray(prefs.getString(KEY_CUSTOM_THEMES, null).orEmpty())
        val activeId = prefs.getString(KEY_CUSTOM_ID, null)
        customTheme = activeId?.let { id -> (customThemes + SignatureThemes.all).firstOrNull { it.id.equals(id, ignoreCase = true) } }
        val defaultTheme = if (skin.preferredLight) AppTheme.Light else AppTheme.Dark
        val storedTheme = prefs.getString(KEY_THEME, null)
        _theme = if (storedTheme != null) AppTheme.fromId(storedTheme) else customTheme?.mode ?: defaultTheme
        _accent = AccentChoice.fromId(prefs.getString(KEY_ACCENT, null))
        _playerBackground = PlayerBackgroundStyle.fromId(prefs.getString(KEY_PLAYER_BG, null))
        _artworkCorners = ArtworkCornerStyle.fromId(prefs.getString(KEY_CORNERS, null))
        _listDensity = ListDensity.fromId(prefs.getString(KEY_DENSITY, null))
        _miniPlayerStyle = MiniPlayerStyle.fromId(prefs.getString(KEY_MINI, null))
        _hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true)
        _movingBackdrops = prefs.getBoolean(KEY_MOVING, true)
        _iconFollowsTheme = prefs.getBoolean(KEY_ICON_FOLLOWS, true)
        appIcon = AppIconChoice.fromId(prefs.getString(KEY_ICON, null))
        _autoThemeEnabled = prefs.getBoolean(KEY_AUTO_ENABLED, false)
        _daySkin = AppSkin.fromId(prefs.getString(KEY_AUTO_DAY_SKIN, null)) ?: AppSkin.Vinyl
        _nightSkin = AppSkin.fromId(prefs.getString(KEY_AUTO_NIGHT_SKIN, null)) ?: AppSkin.Arcade
        _dayStart = prefs.getInt(KEY_AUTO_DAY_START, 7)
        _nightStart = prefs.getInt(KEY_AUTO_NIGHT_START, 20)
        initialized = true
        touch()
        applyAutoTheme(app)
    }

    /** Reads the preferences again after a backup restore and applies the restored theme. */
    fun reload(context: Context) {
        initialized = false
        previewTheme = null
        init(context.applicationContext)
        if (iconFollowsTheme) syncIcon()
    }

    /** Light or dark mode currently applied. */
    val isDark: Boolean
        get() {
            version
            return when (theme) {
                AppTheme.Light -> false
                AppTheme.Dark -> true
                AppTheme.System -> systemDark
            }
        }

    val activeCustomTheme: CustomTheme? get() = previewTheme ?: customTheme

    /** Everything needed to draw the current look. Subscribes to changes when read in composition. */
    val look: ThemeLook
        get() {
            version
            cachedLook?.let { return it }
            val custom = previewTheme ?: customTheme
            val dark = isDark
            val base = if (custom != null) Looks.forCustom(custom, dark) else Looks.forSkin(skin, dark)
            val chosen: Color? = when (accent) {
                AccentChoice.Theme -> null
                AccentChoice.Artwork -> artworkColor
                else -> accent.value?.let { Color(it) }
            }
            val result = if (chosen == null) base else base.copy(colors = base.colors.copy(accent = chosen))
            cachedLook = result
            return result
        }

    /** Accent actually applied to the app. */
    val resolvedAccent: Color
        get() = look.colors.accent

    fun setSystemDark(dark: Boolean) {
        if (systemDark != dark) {
            _systemDark = dark
            touch()
        }
    }

    fun setArtworkColor(color: Color?) {
        if (artworkColor != color) {
            _artworkColor = color
            touch()
        }
    }

    private fun resetOverrides(mode: AppTheme) {
        _theme = mode
        _accent = AccentChoice.Theme
        _playerBackground = PlayerBackgroundStyle.Theme
        _artworkCorners = ArtworkCornerStyle.Theme
        preferences?.edit {
            putString(KEY_THEME, mode.id)
            putString(KEY_ACCENT, AccentChoice.Theme.id)
            putString(KEY_PLAYER_BG, PlayerBackgroundStyle.Theme.id)
            putString(KEY_CORNERS, ArtworkCornerStyle.Theme.id)
        }
    }

    /** Switches to an original theme, with the mode, accent and shapes it was designed for. */
    fun apply(value: AppSkin) {
        previewTheme = null
        customTheme = null
        skin = value
        resetOverrides(if (value.preferredLight) AppTheme.Light else AppTheme.Dark)
        preferences?.edit {
            putString(KEY_SKIN, value.id)
            remove(KEY_CUSTOM_ID)
        }
        touch()
        syncIcon()
    }

    /** Switches to a custom or signature theme, added to the list if it is new. */
    fun apply(value: CustomTheme) {
        val clean = value.sanitized()
        if (!SignatureThemes.contains(clean)) save(clean)
        previewTheme = null
        skin = clean.base
        customTheme = clean
        resetOverrides(clean.mode)
        preferences?.edit {
            putString(KEY_SKIN, clean.base.id)
            putString(KEY_CUSTOM_ID, clean.id)
        }
        touch()
        syncIcon()
    }

    /** Adds the theme, or replaces the one with the same identifier. */
    fun save(custom: CustomTheme) {
        val clean = custom.sanitized()
        val updated = if (customThemes.any { it.id == clean.id }) {
            customThemes.map { if (it.id == clean.id) clean else it }
        } else {
            customThemes + clean
        }
        customThemes = updated
        preferences?.edit { putString(KEY_CUSTOM_THEMES, ThemeJson.encodeArray(updated)) }
        touch()
    }

    /** Deleting the theme in use goes back to the original theme it comes from. */
    fun delete(custom: CustomTheme) {
        if (SignatureThemes.contains(custom)) return
        val updated = customThemes.filterNot { it.id == custom.id }
        customThemes = updated
        preferences?.edit { putString(KEY_CUSTOM_THEMES, ThemeJson.encodeArray(updated)) }
        if (customTheme?.id == custom.id) apply(custom.base)
        touch()
    }

    fun duplicate(custom: CustomTheme): CustomTheme {
        val copy = custom.duplicated()
        save(copy)
        return copy
    }

    fun preview(custom: CustomTheme) {
        previewTheme = custom
        touch()
    }

    fun endPreview() {
        if (previewTheme != null) {
            previewTheme = null
            touch()
        }
    }

    fun setTheme(value: AppTheme) {
        _theme = value
        previewTheme = null
        preferences?.edit { putString(KEY_THEME, value.id) }
        touch()
    }

    fun setAccent(value: AccentChoice) {
        _accent = value
        preferences?.edit { putString(KEY_ACCENT, value.id) }
        touch()
    }

    fun setPlayerBackground(value: PlayerBackgroundStyle) {
        _playerBackground = value
        preferences?.edit { putString(KEY_PLAYER_BG, value.id) }
        touch()
    }

    fun setArtworkCorners(value: ArtworkCornerStyle) {
        _artworkCorners = value
        preferences?.edit { putString(KEY_CORNERS, value.id) }
        touch()
    }

    fun setListDensity(value: ListDensity) {
        _listDensity = value
        preferences?.edit { putString(KEY_DENSITY, value.id) }
        touch()
    }

    fun setMiniPlayerStyle(value: MiniPlayerStyle) {
        _miniPlayerStyle = value
        preferences?.edit { putString(KEY_MINI, value.id) }
        touch()
    }

    fun setHapticsEnabled(value: Boolean) {
        _hapticsEnabled = value
        preferences?.edit { putBoolean(KEY_HAPTICS, value) }
        touch()
    }

    fun setMovingBackdrops(value: Boolean) {
        _movingBackdrops = value
        preferences?.edit { putBoolean(KEY_MOVING, value) }
        touch()
    }

    fun setIconFollowsTheme(value: Boolean) {
        _iconFollowsTheme = value
        preferences?.edit { putBoolean(KEY_ICON_FOLLOWS, value) }
        touch()
        if (value) syncIcon()
    }

    fun setAutoThemeEnabled(value: Boolean) {
        _autoThemeEnabled = value
        preferences?.edit { putBoolean(KEY_AUTO_ENABLED, value) }
        touch()
        if (value) appContext?.let { applyAutoTheme(it) }
    }

    fun setDaySkin(value: AppSkin) {
        _daySkin = value
        preferences?.edit { putString(KEY_AUTO_DAY_SKIN, value.id) }
        touch()
    }

    fun setNightSkin(value: AppSkin) {
        _nightSkin = value
        preferences?.edit { putString(KEY_AUTO_NIGHT_SKIN, value.id) }
        touch()
    }

    fun setDayStart(value: Int) {
        _dayStart = value.coerceIn(0, 23)
        preferences?.edit { putInt(KEY_AUTO_DAY_START, dayStart) }
        touch()
    }

    fun setNightStart(value: Int) {
        _nightStart = value.coerceIn(0, 23)
        preferences?.edit { putInt(KEY_AUTO_NIGHT_START, nightStart) }
        touch()
    }

    /** Default options of the current theme. */
    fun reset() {
        val active = customTheme
        if (active != null) apply(active) else apply(skin)
        _listDensity = ListDensity.Comfortable
        _miniPlayerStyle = MiniPlayerStyle.Floating
        _hapticsEnabled = true
        _movingBackdrops = true
        _iconFollowsTheme = true
        preferences?.edit {
            putString(KEY_DENSITY, listDensity.id)
            putString(KEY_MINI, miniPlayerStyle.id)
            putBoolean(KEY_HAPTICS, true)
            putBoolean(KEY_MOVING, true)
            putBoolean(KEY_ICON_FOLLOWS, true)
        }
        touch()
        syncIcon()
    }

    /**
     * Applies the day or night theme when automatic change is on. A theme chosen by hand
     * stays until the next change of period or skin, as on iOS (`AutoTheme`).
     */
    fun applyAutoTheme(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val prefs = preferences ?: context.applicationContext.getSharedPreferences("appearance", Context.MODE_PRIVATE).also { preferences = it }
        if (!autoThemeEnabled) {
            prefs.edit { remove(KEY_AUTO_LAST) }
            return
        }
        if (previewTheme != null) return
        val hour = Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY)
        val night = isNightHour(hour, dayStart, nightStart)
        val target = if (night) nightSkin else daySkin
        val change = "${if (night) "night" else "day"}:${target.id}"
        if (prefs.getString(KEY_AUTO_LAST, null) == change) return
        prefs.edit { putString(KEY_AUTO_LAST, change) }
        if (customTheme != null || skin != target) apply(target)
    }

    // MARK: - App icon

    private fun setIconComponent(context: Context, choice: AppIconChoice): Boolean {
        val manager = context.packageManager
        val packageName = context.packageName
        val target = ComponentName(packageName, "$packageName.${choice.alias}")
        // The aliases are declared in the manifest; without them the change is refused.
        // Disabled aliases are only visible with MATCH_DISABLED_COMPONENTS, so keep that flag.
        try {
            manager.getActivityInfo(target, PackageManager.MATCH_DISABLED_COMPONENTS)
        } catch (_: PackageManager.NameNotFoundException) {
            return false
        } catch (_: RuntimeException) {
            return false
        }
        return try {
            manager.setComponentEnabledSetting(target, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            for (other in AppIconChoice.entries) {
                if (other == choice) continue
                val component = ComponentName(packageName, "$packageName.${other.alias}")
                try {
                    manager.getActivityInfo(component, PackageManager.MATCH_DISABLED_COMPONENTS)
                    manager.setComponentEnabledSetting(
                        component,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                } catch (_: PackageManager.NameNotFoundException) {
                    // Alias not declared: nothing to disable.
                } catch (_: RuntimeException) {
                    // Ignore this alias.
                }
            }
            appIcon = choice
            preferences?.edit { putString(KEY_ICON, choice.id) }
            touch()
            true
        } catch (_: RuntimeException) {
            false
        }
    }

    /** Changes the launcher icon. Returns false when the system refused or aliases are missing. */
    fun applyIcon(context: Context, choice: AppIconChoice): Boolean {
        val done = setIconComponent(context, choice)
        if (done && iconFollowsTheme) setIconFollowsTheme(false)
        return done
    }

    /** Keeps the app icon in line with the theme when "follow the theme" is on. */
    private fun syncIcon() {
        if (!iconFollowsTheme) return
        val context = appContext ?: return
        val target = customTheme?.let { AppIconChoice.of(it.base) } ?: AppIconChoice.of(skin)
        if (target != appIcon) setIconComponent(context, target)
    }
}

/** Empties the cover image cache (memory and disk). */
fun clearImageCache(context: Context) {
    val loader = context.imageLoader
    loader.memoryCache?.clear()
    loader.diskCache?.clear()
}
