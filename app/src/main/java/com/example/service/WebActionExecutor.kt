package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

data class WebActionOutcome(
    val ok: Boolean,
    val observation: String
)

class WebActionExecutor(private val context: Context) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun fetchUrl(rawUrl: String): WebActionOutcome = withContext(Dispatchers.IO) {
        val url = normalizeUrl(rawUrl)
        if (url.isBlank()) {
            return@withContext WebActionOutcome(false, "Empty URL supplied for web_fetch")
        }
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "LilithOS-Harness/2.4 Android")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val title = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                    .find(body)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                val text = body
                    .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
                    .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
                    .replace(Regex("<[^>]+>"), " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .take(2600)
                WebActionOutcome(
                    ok = resp.isSuccessful,
                    observation = "HTTP ${resp.code} | Title: ${title.ifBlank { url }}\n$text"
                )
            }
        }.getOrElse { err ->
            WebActionOutcome(false, "web_fetch failed: ${err.message ?: err.javaClass.simpleName}")
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun clickInWebView(rawUrl: String, targetSelectorOrText: String): WebActionOutcome {
        val url = normalizeUrl(rawUrl)
        if (url.isBlank()) {
            return WebActionOutcome(false, "Missing URL for web_click")
        }
        return withContext(Dispatchers.Main) {
            withTimeoutOrNull(14_000L) {
                suspendCancellableCoroutine { cont ->
                    var finished = false
                    val webView = WebView(context)
                    fun finish(outcome: WebActionOutcome) {
                        if (!finished && cont.isActive) {
                            finished = true
                            runCatching { webView.destroy() }
                            cont.resume(outcome)
                        }
                    }

                    webView.settings.javaScriptEnabled = true
                    webView.settings.domStorageEnabled = true
                    webView.webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                            val escaped = targetSelectorOrText
                                .replace("\\", "\\\\")
                                .replace("'", "\\'")
                            val js = """
                                (function() {
                                  var q = '$escaped';
                                  var el = null;
                                  try { el = document.querySelector(q); } catch(e) {}
                                  if (!el && q) {
                                    var all = document.querySelectorAll('a,button,[role="button"],input[type="submit"]');
                                    for (var i = 0; i < all.length; i++) {
                                      if ((all[i].innerText || all[i].value || '').toLowerCase().indexOf(q.toLowerCase()) !== -1) {
                                        el = all[i];
                                        break;
                                      }
                                    }
                                  }
                                  if (el) {
                                    el.click();
                                    return 'CLICKED:' + (el.innerText || el.tagName) + ' @ ' + document.title;
                                  }
                                  return 'NOT_FOUND:' + document.title + ' | ' + (document.body ? document.body.innerText.slice(0, 600) : '');
                                })();
                            """.trimIndent()
                            webView.evaluateJavascript(js) { rawResult ->
                                val clean = rawResult?.trim('"')?.replace("\\n", "\n").orEmpty()
                                val ok = clean.startsWith("CLICKED:")
                                finish(WebActionOutcome(ok, clean.ifBlank { "Loaded $loadedUrl" }))
                            }
                        }
                    }
                    cont.invokeOnCancellation { runCatching { webView.destroy() } }
                    webView.loadUrl(url)
                }
            } ?: WebActionOutcome(false, "WebView web_click timed out loading $url")
        }
    }

    private fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "https://$trimmed"
    }
}
