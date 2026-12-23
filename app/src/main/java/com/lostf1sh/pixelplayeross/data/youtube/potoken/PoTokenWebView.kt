// Adapted from NewPipe (https://github.com/TeamNewPipe/NewPipe, GPLv3),
// app/src/main/java/org/schabi/newpipe/util/potoken/PoTokenWebView.kt. RxJava replaced with coroutines.
package com.lostf1sh.pixelplayeross.data.youtube.potoken

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.annotation.MainThread
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.ConcurrentHashMap

/**
 * Runs YouTube's BotGuard in a hidden WebView to make proof-of-origin tokens (poTokens). With a
 * poToken and its visitorData, YouTube treats the web player request as coming from a real
 * browser, which gets past "Sign in to confirm you're not a bot" on many flagged networks.
 */
@SuppressLint("SetJavaScriptEnabled")
class PoTokenWebView private constructor(
    context: Context,
    private val http: OkHttpClient,
    private val ready: CompletableDeferred<PoTokenWebView>,
    private val keys: BotGuardKeys,
) {
    private val webView = WebView(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val pending = ConcurrentHashMap<String, CompletableDeferred<String>>()
    @Volatile private var expiresAtMs = 0L

    init {
        webView.settings.javaScriptEnabled = true
        webView.settings.safeBrowsingEnabled = false
        webView.settings.userAgentString = USER_AGENT
        webView.settings.blockNetworkLoads = true // BotGuard's requests go through OkHttp
        webView.addJavascriptInterface(this, JS_INTERFACE)
        webView.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                if (m.message().contains("Uncaught")) {
                    val error = BadWebViewException("\"${m.message()}\", source: ${m.sourceId()} (${m.lineNumber()})")
                    failInit(error)
                    pending.keys.toList().forEach { pending.remove(it)?.completeExceptionally(error) }
                }
                return super.onConsoleMessage(m)
            }
        }
    }

    private fun loadHtml(context: Context) {
        scope.launch {
            try {
                val html = withContext(Dispatchers.IO) {
                    context.assets.open("po_token.html").bufferedReader().use { it.readText() }
                }
                webView.loadDataWithBaseURL(
                    "https://www.youtube.com",
                    html.replaceFirst("</script>", "\n$JS_INTERFACE.downloadAndRunBotguard()</script>"),
                    "text/html", "utf-8", null,
                )
            } catch (e: Exception) {
                failInit(e)
            }
        }
    }

    @JavascriptInterface
    fun downloadAndRunBotguard() {
        botguardRequest("https://www.youtube.com/api/jnn/v1/Create", "[ \"${keys.requestKey}\" ]") { body ->
            val challenge = parseChallengeData(body)
            webView.evaluateJavascript(
                """try {
                    data = $challenge
                    runBotGuard(data).then(function (result) {
                        this.webPoSignalOutput = result.webPoSignalOutput
                        $JS_INTERFACE.onRunBotguardResult(result.botguardResponse)
                    }, function (error) {
                        $JS_INTERFACE.onJsInitializationError(error + "\n" + error.stack)
                    })
                } catch (error) {
                    $JS_INTERFACE.onJsInitializationError(error + "\n" + error.stack)
                }""",
                null,
            )
        }
    }

    @JavascriptInterface
    fun onJsInitializationError(error: String) = failInit(buildExceptionForJsError(error))

    @JavascriptInterface
    fun onRunBotguardResult(botguardResponse: String) {
        botguardRequest(
            "https://www.youtube.com/api/jnn/v1/GenerateIT",
            "[ \"${keys.requestKey}\", \"$botguardResponse\" ]",
        ) { body ->
            val (integrityToken, expiresInSeconds) = parseIntegrityTokenData(body)
            // 10 minutes of margin
            expiresAtMs = System.currentTimeMillis() + (expiresInSeconds - 600) * 1000
            webView.evaluateJavascript("this.integrityToken = $integrityToken") { ready.complete(this) }
        }
    }

    /** Makes a poToken for [identifier] (the visitorData for streaming, the video id for the player). */
    suspend fun generate(identifier: String): String {
        val result = CompletableDeferred<String>()
        pending[identifier]?.let { return it.await() }
        pending[identifier] = result
        withContext(Dispatchers.Main) {
            webView.evaluateJavascript(
                """try {
                    identifier = "$identifier"
                    u8Identifier = ${stringToU8(identifier)}
                    poTokenU8 = obtainPoToken(webPoSignalOutput, integrityToken, u8Identifier)
                    poTokenU8String = ""
                    for (i = 0; i < poTokenU8.length; i++) {
                        if (i != 0) poTokenU8String += ","
                        poTokenU8String += poTokenU8[i]
                    }
                    $JS_INTERFACE.onObtainPoTokenResult(identifier, poTokenU8String)
                } catch (error) {
                    $JS_INTERFACE.onObtainPoTokenError(identifier, error + "\n" + error.stack)
                }""",
                null,
            )
        }
        return result.await()
    }

    @JavascriptInterface
    fun onObtainPoTokenError(identifier: String, error: String) {
        pending.remove(identifier)?.completeExceptionally(buildExceptionForJsError(error))
    }

    @JavascriptInterface
    fun onObtainPoTokenResult(identifier: String, poTokenU8: String) {
        val deferred = pending.remove(identifier) ?: return
        runCatching { u8ToBase64(poTokenU8) }
            .onSuccess { deferred.complete(it) }
            .onFailure { deferred.completeExceptionally(it) }
    }

    fun isExpired(): Boolean = System.currentTimeMillis() > expiresAtMs

    private fun botguardRequest(url: String, data: String, onBody: (String) -> Unit) {
        scope.launch {
            try {
                val body = withContext(Dispatchers.IO) {
                    val request = Request.Builder()
                        .url(url)
                        .post(data.toRequestBody("application/json+protobuf".toMediaType()))
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "application/json")
                        .header("x-goog-api-key", keys.apiKey)
                        .header("x-user-agent", "grpc-web-javascript/0.1")
                        .build()
                    http.newCall(request).execute().use { response ->
                        if (response.code != 200) throw PoTokenException("Invalid response code: ${response.code}")
                        response.body.string()
                    }
                }
                onBody(body)
            } catch (e: Exception) {
                failInit(e)
            }
        }
    }

    private fun failInit(error: Throwable) {
        if (ready.isCompleted) return
        Handler(Looper.getMainLooper()).post {
            close()
            ready.completeExceptionally(error)
        }
    }

    @MainThread
    fun close() {
        scope.cancel()
        webView.clearHistory()
        webView.loadUrl("about:blank")
        webView.onPause()
        webView.removeAllViews()
        webView.destroy()
    }

    /** BotGuard's public keys, read from YouTube's own web player script (none are kept in the app). */
    data class BotGuardKeys(val apiKey: String, val requestKey: String)

    companion object {
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.3"
        private const val JS_INTERFACE = "PoTokenWebView"
        private val PLAYER_ID = Regex("""player\\?/([a-zA-Z0-9_-]{8})\\?/""")
        private val API_KEY = Regex("""X-Goog-Api-Key"\]\s*[:=]\s*"(AIza[0-9A-Za-z_-]{35})"""")
        private val REQUEST_KEY = Regex("""html5_web_po_request_key"\);return[^}]{0,120}?"([A-Za-z0-9_-]{16,})"\}""")

        @Volatile private var cachedKeys: Pair<String, BotGuardKeys>? = null

        private fun fetchKeys(http: OkHttpClient): BotGuardKeys {
            fun get(url: String) = http.newCall(Request.Builder().url(url).header("User-Agent", USER_AGENT).build())
                .execute().use { if (it.isSuccessful) it.body.string() else throw PoTokenException("HTTP ${it.code} for $url") }
            val playerId = PLAYER_ID.find(get("https://www.youtube.com/iframe_api"))?.groupValues?.get(1)
                ?: throw PoTokenException("No player id")
            cachedKeys?.takeIf { it.first == playerId }?.let { return it.second }
            for (variant in listOf("player_es6.vflset", "player_ias.vflset")) {
                val script = runCatching { get("https://www.youtube.com/s/player/$playerId/$variant/en_US/base.js") }
                    .getOrNull() ?: continue
                val apiKey = API_KEY.find(script)?.groupValues?.get(1) ?: continue
                val requestKey = REQUEST_KEY.find(script)?.groupValues?.get(1) ?: continue
                return BotGuardKeys(apiKey, requestKey).also { cachedKeys = playerId to it }
            }
            throw PoTokenException("BotGuard keys not found in player $playerId")
        }

        /** Loads BotGuard and gets an integrity token; the result can then make many poTokens. */
        suspend fun create(context: Context, http: OkHttpClient): PoTokenWebView {
            val keys = withContext(Dispatchers.IO) { fetchKeys(http) }
            val ready = CompletableDeferred<PoTokenWebView>()
            withContext(Dispatchers.Main) {
                PoTokenWebView(context, http, ready, keys).loadHtml(context)
            }
            return ready.await()
        }
    }
}
