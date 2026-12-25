package com.misterdownloadmanager.android

import android.util.Log
import android.webkit.WebView
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * The streams (HLS, DASH) whose address doesn't say so. `shouldInterceptRequest` sees only a
 * request's address, so a playlist not named `.m3u8` or `.mpd` went unseen and Video found looked
 * the page up instead. A script in each page and frame looks at the start of what the page's own
 * code fetched (`fetch`, `XMLHttpRequest`), as the desktop add-on recognises such a stream, and
 * tells the app the address through WebView's message channel, which names the frame's origin.
 * It makes no request of its own and changes no answer. A copy-protected stream stays so.
 */
object StreamFinder {
    private const val PORT = "mdmStreams"
    private const val MAX_ADDRESS = 16 * 1024

    /**
     * A stream a page's code fetched; `master`: the playlist that lists its qualities; `played`:
     * not fetched by code but what a `<video>` itself plays, from an address that may not say
     * what it is (`/play?id=1`): a file or a stream, which the look-up tells apart.
     */
    data class Found(val url: String, val master: Boolean, val played: Boolean = false)

    /** A page's message ("m", "p" or "v", a space, the address). Null: not one (any page can send anything). */
    fun read(data: String): Found? {
        if (data.length > MAX_ADDRESS || data.length < 2 || data[0] !in "mpv" || data[1] != ' ') return null
        val url = data.substring(2)
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null
        if (url.any { it <= ' ' }) return null
        return Found(url, data[0] == 'm', data[0] == 'v')
    }

    /** On for the pages `web` loads from here on. A WebView too old for it: nothing changes. */
    fun start(web: WebView, found: (stream: Found, origin: String) -> Unit) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) ||
            !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        ) {
            Log.w(Browser.TAG, "finding unnamed streams needs a newer Android System WebView")
            return
        }
        WebViewCompat.addWebMessageListener(web, PORT, setOf("*")) { _, message, origin, _, _ ->
            // A page can send bytes instead of text, whose `data` throws.
            val text = if (message.type == WebMessageCompat.TYPE_STRING) message.data else null
            text?.let { read(it) }?.let { found(it, origin.toString()) }
        }
        WebViewCompat.addDocumentStartJavaScript(web, JS, setOf("*"))
    }

    /** The page's side. Only the first [HEAD] bytes of an answer are looked at, on a copy. */
    private const val HEAD = 8192
    val JS = """
        (function(){
          var port = window.$PORT; if (!port || window.__mdmStreams) return; window.__mdmStreams = 1;
          var told = {};
          function look(url, text) {
            try {
              text = String(text).slice(0, $HEAD).replace(/^\uFEFF?\s*/, '');
              var hls = text.indexOf('#EXTM3U') === 0;
              if (!hls && !/^(?:<\?xml[^>]*>\s*)?(?:<!--[\s\S]*?-->\s*)*<MPD[\s>]/.test(text)) return;
              var at = new URL(url, document.baseURI).href.split('#')[0];
              if (told[at]) return; told[at] = 1;
              port.postMessage((!hls || text.indexOf('#EXT-X-STREAM-INF') >= 0 ? 'm ' : 'p ') + at);
            } catch (e) {}
          }
          function bytes(b) { return new TextDecoder().decode(b); }
          function head(r) {
            var reader = r.body.getReader(), got = '', dec = new TextDecoder();
            function end() { reader.cancel().catch(function(){}); look(r.url, got); }
            function next() { return reader.read().then(function(p) {
              if (p.value) got += dec.decode(p.value, { stream: true });
              if (p.done || got.length >= $HEAD || !/^\uFEFF?\s*(?:#|<|$)/.test(got)) end(); else return next(); }); }
            next().catch(function(){});
          }
          var get = window.fetch;
          if (get) window.fetch = function() {
            var asked = get.apply(this, arguments);
            asked.then(function(r) { try {
              if (r.ok && r.body && !r.bodyUsed && /^https?:/.test(r.url)) head(r.clone());
            } catch (e) {} }, function(){});
            return asked; };
          document.addEventListener('playing', function(e) { try {
            var v = e.target, a = v instanceof HTMLVideoElement ? v.currentSrc.split('#')[0] : '';
            if (!/^https?:/.test(a) || told['v' + a]) return; told['v' + a] = 1;
            port.postMessage('v ' + a);
          } catch (e) {} }, true);
          var X = XMLHttpRequest.prototype, go = X.send;
          X.send = function() {
            this.addEventListener('load', function() { try {
              var x = this, t = x.responseType, a = x.response;
              if (x.status < 200 || x.status > 299 || !a || !/^https?:/.test(x.responseURL)) return;
              if (t === '' || t === 'text') look(x.responseURL, a.slice(0, $HEAD));
              else if (t === 'arraybuffer') look(x.responseURL, bytes(new Uint8Array(a, 0, Math.min(a.byteLength, $HEAD))));
              else if (t === 'blob') { var u = x.responseURL; a.slice(0, $HEAD).text().then(function(s) { look(u, s); }, function(){}); }
            } catch (e) {} }, { once: true });
            return go.apply(this, arguments); };
        })();
    """.trimIndent()
}
