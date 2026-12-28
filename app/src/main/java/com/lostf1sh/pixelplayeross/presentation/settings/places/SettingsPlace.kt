package com.lostf1sh.pixelplayeross.presentation.settings.places

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import com.lostf1sh.pixelplayeross.presentation.model.SettingsCategory
import com.lostf1sh.pixelplayeross.presentation.navigation.Screen

/**
 * The 26 individual Settings sub-sections, each backed by its own live custom-painted miniature
 * illustration mirroring Mornye's `SettingsPart` taxonomy.
 */
enum class SettingsPart(val label: String) {
    Theme("Theme"),
    Layout("Layout"),
    Text("Text & motion"),
    Player("Player"),
    Lock("Lock screen"),
    Sound("Sound"),
    UpNext("Up next"),
    Controls("Controls"),
    Output("Output"),
    Reading("Reading"),
    Language("Language"),
    Sources("Sources"),
    Folders("Folders"),
    Network("Network"),
    Devices("Devices"),
    Spoken("Spoken"),
    Quality("Quality"),
    Extensions("Extensions"),
    Files("Files"),
    Tags("Tags"),
    Storage("Storage"),
    General("General"),
    Outside("Notifications"),
    Backup("Backup"),
    Accounts("Accounts"),
    About("About");
}

/**
 * The 17 bento tiles of the illustrated Settings page (5 wide group-leading tiles).
 */
enum class SettingsPlace(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val parts: List<SettingsPart>,
    val leads: Boolean = false,
) {
    Appearance(
        title = "Appearance",
        subtitle = "Theme, colors & motion",
        icon = Icons.Rounded.Palette,
        parts = listOf(SettingsPart.Theme, SettingsPart.Text),
        leads = true,
    ),
    Layout(
        title = "Layout",
        subtitle = "Library grid & density",
        icon = Icons.Rounded.GridView,
        parts = listOf(SettingsPart.Layout),
    ),
    Player(
        title = "Player",
        subtitle = "Artwork & lock screen",
        icon = Icons.Rounded.SmartDisplay,
        parts = listOf(SettingsPart.Player, SettingsPart.Lock),
    ),
    Playback(
        title = "Playback",
        subtitle = "Queue, crossfade & controls",
        icon = Icons.Rounded.PlayCircle,
        parts = listOf(SettingsPart.UpNext, SettingsPart.Controls),
        leads = true,
    ),
    Sound(
        title = "Sound",
        subtitle = "Equalizer & output",
        icon = Icons.Rounded.GraphicEq,
        parts = listOf(SettingsPart.Sound, SettingsPart.Output),
    ),
    Lyrics(
        title = "Lyrics",
        subtitle = "Reading, language & sources",
        icon = Icons.Rounded.Lyrics,
        parts = listOf(SettingsPart.Reading, SettingsPart.Language, SettingsPart.Sources),
    ),
    Library(
        title = "Library",
        subtitle = "Folders & streaming",
        icon = Icons.Rounded.LibraryMusic,
        parts = listOf(SettingsPart.Folders, SettingsPart.Network),
        leads = true,
    ),
    Devices(
        title = "Devices",
        subtitle = "Capabilities & audio",
        icon = Icons.Rounded.Devices,
        parts = listOf(SettingsPart.Devices),
    ),
    Spoken(
        title = "Spoken",
        subtitle = "Podcasts & audiobooks",
        icon = Icons.Rounded.Podcasts,
        parts = listOf(SettingsPart.Spoken),
    ),
    Downloads(
        title = "Downloads",
        subtitle = "Offline quality & queue",
        icon = Icons.Rounded.CloudDownload,
        parts = listOf(SettingsPart.Quality),
        leads = true,
    ),
    Files(
        title = "Files",
        subtitle = "Naming & embedded tags",
        icon = Icons.Rounded.Folder,
        parts = listOf(SettingsPart.Files, SettingsPart.Tags),
    ),
    Extensions(
        title = "Sources",
        subtitle = "Online providers",
        icon = Icons.Rounded.Extension,
        parts = listOf(SettingsPart.Extensions),
    ),
    General(
        title = "General",
        subtitle = "Navigation & alerts",
        icon = Icons.Rounded.Settings,
        parts = listOf(SettingsPart.General, SettingsPart.Outside),
        leads = true,
    ),
    Storage(
        title = "Storage",
        subtitle = "Cache & library size",
        icon = Icons.Rounded.Storage,
        parts = listOf(SettingsPart.Storage),
    ),
    Backup(
        title = "Backup",
        subtitle = "Export & restore",
        icon = Icons.Rounded.SettingsBackupRestore,
        parts = listOf(SettingsPart.Backup),
    ),
    Accounts(
        title = "Accounts",
        subtitle = "Connected services",
        icon = Icons.Rounded.AccountCircle,
        parts = listOf(SettingsPart.Accounts),
    ),
    About(
        title = "About",
        subtitle = "Version & licenses",
        icon = Icons.Rounded.Info,
        parts = listOf(SettingsPart.About),
    );

    /** Maps each bento tile onto PixelPlayer's real settings route. */
    fun destinationRoute(): String = when (this) {
        Appearance, Layout, Player -> Screen.SettingsCategory.createRoute(SettingsCategory.APPEARANCE.id)
        Playback -> Screen.SettingsCategory.createRoute(SettingsCategory.PLAYBACK.id)
        Sound -> Screen.Equalizer.createRoute()
        Lyrics -> Screen.LyricsSettings.createRoute()
        Library, Spoken -> Screen.SettingsCategory.createRoute(SettingsCategory.LIBRARY.id)
        Devices -> Screen.DeviceCapabilities.createRoute()
        Downloads, Files, Extensions -> Screen.CloudDownloads.route
        General, Storage -> Screen.SettingsCategory.createRoute(SettingsCategory.BEHAVIOR.id)
        Backup -> Screen.SettingsCategory.createRoute(SettingsCategory.BACKUP_RESTORE.id)
        Accounts -> Screen.Accounts.createRoute()
        About -> Screen.About.route
    }
}

/** Resolved tile surface colors following Mornye's Material Expressive hierarchy. */
@Immutable
data class PlaceTileColors(
    val ground: Color,
    val onGround: Color,
    val quiet: Color,
)

/**
 * - `Appearance`: `primaryContainer` / `onPrimaryContainer`
 * - `General`: `tertiaryContainer` / `onTertiaryContainer`
 * - All others: elevated group surface (`surfaceContainerHigh`) / `onSurface`
 *
 * As any tile opens (`open: 0 -> 1`), its background smoothly lerps into `primaryContainer`.
 */
fun placeTileColors(
    scheme: ColorScheme,
    place: SettingsPlace,
    open: Float = 0f,
): PlaceTileColors {
    val t = open.coerceIn(0f, 1f)
    val baseGround: Color
    val baseOn: Color
    val quiet: Color
    when (place) {
        SettingsPlace.Appearance -> {
            baseGround = scheme.primaryContainer
            baseOn = scheme.onPrimaryContainer
            quiet = scheme.onPrimaryContainer.copy(alpha = 0.78f)
        }
        SettingsPlace.General -> {
            baseGround = scheme.tertiaryContainer
            baseOn = scheme.onTertiaryContainer
            quiet = scheme.onTertiaryContainer.copy(alpha = 0.78f)
        }
        else -> {
            baseGround = scheme.surfaceContainerHigh
            baseOn = scheme.onSurface
            quiet = scheme.onSurfaceVariant
        }
    }
    return PlaceTileColors(
        ground = lerp(baseGround, scheme.primaryContainer, t),
        onGround = lerp(baseOn, scheme.onPrimaryContainer, t),
        quiet = quiet,
    )
}

/** Pictures larger than their tile box softly gradient-fade toward the label edge. */
val EdgeDissolveParts: Set<SettingsPart> = setOf(
    SettingsPart.Layout,
    SettingsPart.Player,
    SettingsPart.Reading,
    SettingsPart.Folders,
)
