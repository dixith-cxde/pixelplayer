package com.lostf1sh.pixelplayeross.presentation.settings.places

import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.presentation.model.SettingsCategory
import com.lostf1sh.pixelplayeross.presentation.navigation.Screen

/** The surface family a tile sits on, so the page reads as groups instead of one grey sheet. */
enum class PlaceTone { Primary, Secondary, Tertiary, Plain }

/**
 * The tiles of the illustrated Settings page: exactly one per real settings page. A tile opens its
 * page directly, so there is no in-between step and no two tiles lead to the same place.
 *
 * [leads] tiles take a full row and start a group; the rest sit two to a row.
 */
enum class SettingsPlace(
    @StringRes val title: Int,
    @StringRes val subtitle: Int,
    val route: String,
    val leads: Boolean = false,
    val tone: PlaceTone = PlaceTone.Plain,
) {
    Appearance(
        SettingsCategory.APPEARANCE,
        leads = true,
        tone = PlaceTone.Primary,
    ),
    Library(SettingsCategory.LIBRARY),
    Playback(SettingsCategory.PLAYBACK),
    Equalizer(
        title = R.string.settings_category_equalizer_title,
        subtitle = R.string.settings_category_equalizer_subtitle,
        route = Screen.Equalizer.createRoute(),
        leads = true,
        tone = PlaceTone.Tertiary,
    ),
    Lyrics(
        title = R.string.setcat_lyrics_title,
        subtitle = R.string.setcat_lyrics_subtitle,
        route = Screen.LyricsSettings.createRoute(),
    ),
    Behavior(SettingsCategory.BEHAVIOR),
    Downloads(
        title = R.string.cloud_downloads_title,
        subtitle = R.string.cloud_downloads_settings_subtitle,
        route = Screen.CloudDownloads.route,
        leads = true,
        tone = PlaceTone.Secondary,
    ),
    Accounts(
        title = R.string.settings_accounts_row_title,
        subtitle = R.string.settings_accounts_row_subtitle,
        route = Screen.Accounts.createRoute(),
    ),
    Backup(SettingsCategory.BACKUP_RESTORE),
    Device(
        title = R.string.settings_category_device_capabilities_title,
        subtitle = R.string.settings_category_device_capabilities_subtitle,
        route = Screen.DeviceCapabilities.createRoute(),
    ),
    Developer(SettingsCategory.DEVELOPER),
    Updates(
        title = R.string.updates_title,
        subtitle = R.string.updates_settings_subtitle,
        route = Screen.Updates.route,
    ),
    About(
        title = R.string.settings_category_about_title,
        subtitle = R.string.settings_category_about_subtitle,
        route = Screen.About.route,
    ),
    ;

    constructor(
        category: SettingsCategory,
        leads: Boolean = false,
        tone: PlaceTone = PlaceTone.Plain,
    ) : this(
        title = category.titleRes,
        subtitle = category.subtitleRes,
        route = Screen.SettingsCategory.createRoute(category.id),
        leads = leads,
        tone = tone,
    )
}

@Immutable
data class PlaceTileColors(
    val ground: Color,
    val onGround: Color,
    val quiet: Color,
)

fun placeTileColors(scheme: ColorScheme, tone: PlaceTone): PlaceTileColors = when (tone) {
    PlaceTone.Primary -> tileColors(scheme.primaryContainer, scheme.onPrimaryContainer)
    PlaceTone.Secondary -> tileColors(scheme.secondaryContainer, scheme.onSecondaryContainer)
    PlaceTone.Tertiary -> tileColors(scheme.tertiaryContainer, scheme.onTertiaryContainer)
    PlaceTone.Plain -> PlaceTileColors(scheme.surfaceContainerHigh, scheme.onSurface, scheme.onSurfaceVariant)
}

private fun tileColors(ground: Color, onGround: Color) =
    PlaceTileColors(ground, onGround, onGround.copy(alpha = 0.78f))
