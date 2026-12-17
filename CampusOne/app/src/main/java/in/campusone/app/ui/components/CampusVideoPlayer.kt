package `in`.campusone.app.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import java.net.URI

/**
 * Inline, tap-to-play preview for trusted video providers.
 * It does not autoplay, download videos or expose a JavaScript bridge to page content.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CampusVideoPlayer(sourceUrl: String, modifier: Modifier = Modifier) {
    val embedUrl = campusVideoEmbedUrl(sourceUrl) ?: return
    val context = LocalContext.current
    val webView = remember(context, embedUrl) {
        WebView(context).apply {
            setBackgroundColor(AndroidColor.BLACK)
            overScrollMode = WebView.OVER_SCROLL_NEVER
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                mediaPlaybackRequiresUserGesture = true
                mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                builtInZoomControls = false
                displayZoomControls = false
            }
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                private val trustedHosts = setOf(
                    "youtube.com", "youtube-nocookie.com", "youtu.be",
                    "youtube.googleapis.com", "youtubei.googleapis.com",
                    "ytimg.com", "googlevideo.com", "ggpht.com",
                    "vimeo.com", "vimeocdn.com",
                    "dailymotion.com", "dmcdn.net"
                )

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame) return false
                    val uri = request.url
                    if (uri.scheme != "https") return true
                    val host = uri.host?.lowercase() ?: return true
                    return trustedHosts.none { host == it || host.endsWith(".$it") }
                }
            }

            val origin = runCatching {
                val uri = URI(embedUrl)
                "https://${uri.host}/"
            }.getOrDefault("https://www.youtube-nocookie.com/")
            val html = """
                <!doctype html>
                <html>
                <head>
                  <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1">
                  <style>
                    html,body { margin:0; padding:0; width:100%; height:100%; overflow:hidden; background:#000; }
                    iframe { width:100%; height:100%; border:0; display:block; }
                  </style>
                </head>
                <body>
                  <iframe src="$embedUrl"
                    title="Campus video"
                    allow="accelerometer; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share"
                    referrerpolicy="strict-origin-when-cross-origin"
                    allowfullscreen></iframe>
                </body>
                </html>
            """.trimIndent()
            loadDataWithBaseURL(origin, html, "text/html", "UTF-8", null)
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.webChromeClient = null
            webView.webViewClient = WebViewClient()
            webView.removeAllViews()
            webView.destroy()
        }
    }

    AndroidView(
        factory = { webView },
        update = {},
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black)
    )
}
