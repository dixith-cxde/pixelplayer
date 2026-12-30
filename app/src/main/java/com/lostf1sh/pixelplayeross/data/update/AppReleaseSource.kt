package com.lostf1sh.pixelplayeross.data.update

import android.os.Build
import com.lostf1sh.pixelplayeross.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Parsed section of a GitHub release note body. */
data class ReleaseChangelogSection(
    val title: String,
    val items: List<String>,
)

/** Release note entry parsed from the repository's GitHub Releases API. */
data class ReleaseChangelogEntry(
    val version: String,
    val date: String,
    val isPrerelease: Boolean,
    val htmlUrl: String?,
    val sections: List<ReleaseChangelogSection>,
)

/** Looks up the newest published build of each channel. */
@Singleton
class AppReleaseSource @Inject constructor(
    baseClient: OkHttpClient,
) {
    private val client = baseClient.newBuilder()
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", "PixelPlayer/${BuildConfig.VERSION_NAME} ($PROJECT_URL)")
                    .build()
            )
        }
        .build()

    /** Newest release of [channel], or null when the channel has nothing installable for this device. */
    suspend fun latest(channel: UpdateChannel): AppRelease? = withContext(Dispatchers.IO) {
        val abis = Build.SUPPORTED_ABIS.toList()
        val url = when (channel) {
            UpdateChannel.STABLE -> "$GITHUB_RELEASES_API/latest"
            UpdateChannel.ALPHA -> "$GITHUB_RELEASES_API?per_page=30"
        }
        val request = Request.Builder().url(url).header("Accept", "application/json").get().build()
        client.newCall(request).execute().use { response ->
            if (response.code == 404) return@withContext null
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} from $url")
            val body = response.body.string()
            when (channel) {
                UpdateChannel.STABLE -> parseStable(JSONObject(body), abis)
                UpdateChannel.ALPHA -> parseLatestAlpha(JSONArray(body), abis)?.takeIf { it.versionCode != null }
            }
        }
    }

    /** Raw JSON array of recent releases from GitHub, used for the live changelog sheet and cache. */
    suspend fun fetchChangelogRaw(perPage: Int = 20): String = withContext(Dispatchers.IO) {
        val url = "$GITHUB_RELEASES_API?per_page=$perPage"
        val request = Request.Builder().url(url).header("Accept", "application/json").get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} from $url")
            response.body.string()
        }
    }

    companion object {
        private val PROJECT_URL = "https://github.com/${com.lostf1sh.pixelplayeross.BuildConfig.SOURCE_REPO}"

        internal fun releasePageUrl(versionName: String) = "$PROJECT_URL/releases/tag/v$versionName"

        internal fun parseChangelog(releases: JSONArray): List<ReleaseChangelogEntry> =
            (0 until releases.length())
                .mapNotNull { releases.optJSONObject(it) }
                .filterNot { it.optBoolean("draft") }
                .mapNotNull { release ->
                    val tag = release.optString("tag_name").trim()
                    val name = release.optString("name").trim()
                    val version = (tag.ifEmpty { name }).removePrefix("v").trim()
                    if (version.isEmpty()) return@mapNotNull null
                    val date = release.optString("published_at").take(10)
                    val htmlUrl = release.optString("html_url").takeIf { it.startsWith("https://") }
                    val sections = parseReleaseBody(release.optString("body"))
                    ReleaseChangelogEntry(
                        version = version,
                        date = date,
                        isPrerelease = release.optBoolean("prerelease"),
                        htmlUrl = htmlUrl,
                        sections = sections,
                    )
                }

        internal fun parseReleaseBody(body: String): List<ReleaseChangelogSection> {
            val sections = mutableListOf<ReleaseChangelogSection>()
            var currentTitle: String? = null
            var currentItems = mutableListOf<String>()

            fun flush() {
                if (currentItems.isNotEmpty()) {
                    sections.add(
                        ReleaseChangelogSection(
                            title = currentTitle ?: "Release notes",
                            items = currentItems.toList(),
                        )
                    )
                    currentItems = mutableListOf()
                }
            }

            var inHtmlComment = false
            body.lineSequence().forEach { rawLine ->
                val line = rawLine.trim()
                if (inHtmlComment) {
                    if (line.contains("-->")) inHtmlComment = false
                    return@forEach
                }
                if (line.startsWith("<!--")) {
                    if (!line.contains("-->")) inHtmlComment = true
                    return@forEach
                }
                if (line.isEmpty() || line.matches(Regex("^[-*_]{3,}$"))) return@forEach

                val headingMatch = Regex("^#{1,6}\\s+(.+)$").matchEntire(line)
                if (headingMatch != null) {
                    flush()
                    currentTitle = headingMatch.groupValues[1].replace("**", "").trim()
                    return@forEach
                }

                val cleaned = line
                    .removePrefix("- ")
                    .removePrefix("* ")
                    .removePrefix("• ")
                    .replace("**", "")
                    .trim()
                if (cleaned.isNotEmpty()) {
                    currentItems.add(cleaned)
                }
            }
            flush()
            return sections
        }

        /** Release applicationId; debug builds add a suffix but should still see real releases. */
        internal const val PUBLISHED_PACKAGE = "com.pixel.player"
        private const val FDROID_REPO = "https://f-droid.org/repo"
        private val GITHUB_RELEASES_API =
            "https://api.github.com/repos/${com.lostf1sh.pixelplayeross.BuildConfig.SOURCE_REPO}/releases"

        fun fdroidPageUrl(packageName: String) = "https://f-droid.org/packages/$packageName/"

        /** F-Droid's suggested build; F-Droid publishes one universal APK per version code. */
        internal fun parseFdroidPackage(json: JSONObject, packageName: String): AppRelease? {
            val packages = json.optJSONArray("packages") ?: return null
            val versions = (0 until packages.length()).mapNotNull { packages.optJSONObject(it) }
            val suggestedCode = json.optLong("suggestedVersionCode", -1L)
            val chosen = versions.firstOrNull { it.optLong("versionCode", -1L) == suggestedCode }
                ?: versions.maxByOrNull { it.optLong("versionCode", -1L) }
                ?: return null
            val versionCode = chosen.optLong("versionCode", -1L).takeIf { it > 0 } ?: return null
            val versionName = chosen.optString("versionName").takeIf { it.isNotBlank() } ?: return null
            return AppRelease(
                channel = UpdateChannel.STABLE,
                versionName = versionName,
                versionCode = versionCode,
                apkUrl = "$FDROID_REPO/${packageName}_$versionCode.apk",
                apkSizeBytes = null,
                pageUrl = fdroidPageUrl(packageName),
            )
        }

        internal fun parseStable(release: JSONObject, supportedAbis: List<String>): AppRelease? {
            if (release.optBoolean("prerelease") || release.optBoolean("draft")) return null
            if (!release.optString("tag_name").matches(Regex("""v\d+\.\d+\.\d+"""))) return null
            return parseAsset(release, UpdateChannel.STABLE, supportedAbis)
        }

        internal fun parseLatestAlpha(
            releases: JSONArray,
            supportedAbis: List<String>,
        ): AppRelease? =
            (0 until releases.length())
                .mapNotNull { releases.optJSONObject(it) }
                .filter { it.optBoolean("prerelease") && !it.optBoolean("draft") }
                .mapNotNull { release ->
                    val version = AlphaVersion.parse(release.optString("tag_name")) ?: return@mapNotNull null
                    val apk = parseAsset(release, UpdateChannel.ALPHA, supportedAbis) ?: return@mapNotNull null
                    version to apk
                }
                .maxByOrNull { (version, _) -> version }
                ?.second

        private fun parseAsset(
            release: JSONObject,
            channel: UpdateChannel,
            supportedAbis: List<String>,
        ): AppRelease? {
            val tag = release.optString("tag_name")
            val version = tag.removePrefix("v")
            val assets = release.optJSONArray("assets") ?: return null
            for (abi in supportedAbis) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    val url = asset.optString("browser_download_url").takeIf { it.isNotBlank() } ?: continue
                    val code = if (channel == UpdateChannel.ALPHA && name == "PixelPlayerOSS-$version-$abi.apk" &&
                        url == "${PROJECT_URL}OSS/releases/download/$tag/$name" &&
                        release.optString("html_url") == "${PROJECT_URL}OSS/releases/tag/$tag"
                    ) {
                        null
                    } else {
                        val prefix = "PixelPlayer-$version-"
                        val suffix = "-$abi.apk"
                        if (!name.startsWith(prefix) || !name.endsWith(suffix)) continue
                        if (url != "$PROJECT_URL/releases/download/$tag/$name") continue
                        name.removePrefix(prefix).removeSuffix(suffix).toLongOrNull()?.takeIf { it in 1L..2100000000L } ?: continue
                    }
                    return AppRelease(
                        channel = channel,
                        versionName = version,
                        versionCode = code,
                        apkUrl = url,
                        apkSizeBytes = asset.optLong("size", -1L).takeIf { it > 0 },
                        pageUrl = if (code == null) release.getString("html_url") else releasePageUrl(version),
                    )
                }
            }
            return null
        }
    }
}
