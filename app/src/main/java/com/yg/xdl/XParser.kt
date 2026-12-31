package com.yg.xdl

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** 一条媒体（图片 / 视频 / GIF） */
data class MediaItem(
    val kind: String,          // photo | video | gif
    val url: String,           // 直链（图片已是 name=orig）
    val thumb: String?,        // 缩略图
    val width: Int,
    val height: Int,
    val durationMs: Long,
    /** 下载时需要的 Referer（B站有防盗链，X 不需要） */
    val referer: String? = null
) {
    val isVideo: Boolean get() = kind == "video" || kind == "gif"
}

/** 解析后的推文 */
data class TweetResult(
    val id: String,
    val authorName: String,
    val handle: String,
    val avatar: String?,
    val text: String,
    val date: String,
    val media: List<MediaItem>,
    /** 这条内容来自哪个平台（下载时用于文件名前缀与记录） */
    val platform: Platform = Platform.X
)

class ParseException(message: String) : Exception(message)

object XParser {

    internal const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0.0.0 Mobile Safari/537.36"

    private const val FX_STATUS_V2 = "https://api.fxtwitter.com/2/status/"
    private const val FX_STATUS_V1 = "https://api.fxtwitter.com/status/"
    private const val VX_STATUS = "https://api.vxtwitter.com/i/status/"

    /**
     * X / Twitter 推文链接识别（大小写不敏感，可无协议头）：
     *  x.com/xxx/status/123、twitter.com/xxx/status/123、x.com/i/web/status/123、
     *  mobile.twitter.com/...、fxtwitter / vxtwitter / fixupx 镜像链接、.../photo/1 等后缀
     */
    private val TWEET_URL = Regex(
        """(?:https?://)?(?:www\.|mobile\.|m\.)?(?:x|twitter|fxtwitter|vxtwitter|fixupx|twittpr)\.com/((?:i/web|[A-Za-z0-9_]{1,20})/)status(?:es)?/(\d{1,25})""",
        RegexOption.IGNORE_CASE
    )
    private val ONLY_ID = Regex("""^\d{15,25}$""")
    private val TCO = Regex("""https?://t\.co/\w+""")
    private val OG_URL = Regex("""og:url"\s+content="([^"]+)"""")
    private val CANONICAL = Regex("""rel="canonical"\s+href="([^"]+)"""")

    // ---------------------------------------------------------------- 链接处理

    /** 这段文本看起来是不是 X 链接 / 短链 / 纯推文 ID（不联网） */
    fun looksLikeX(text: String): Boolean {
        val t = text.trim()
        return TWEET_URL.containsMatchIn(t) || TCO.containsMatchIn(t) || ONLY_ID.matches(t)
    }

    /** 是否是 t.co 短链（不联网） */
    fun isTcoLink(text: String): Boolean = TCO.containsMatchIn(text)

    /** 从任意分享文本里找出 X 推文链接，输出规范的 x.com 链接 */
    fun findTweetUrl(text: String): String? {
        val m = TWEET_URL.find(text) ?: return null
        val user = m.groupValues[1].trimEnd('/').let { if (it.equals("i/web", true)) "i" else it }
        return "https://x.com/$user/status/${m.groupValues[2]}"
    }

    /** 抽出推文 ID：支持完整链接（含 /i/web/status/、photo/1 后缀、镜像站）、纯 ID、t.co 短链 */
    fun extractId(raw: String): String {
        val text = raw.trim()
        if (text.isEmpty()) throw ParseException("先粘贴一条推文链接")

        TWEET_URL.find(text)?.let { return it.groupValues[2] }
        if (ONLY_ID.matches(text)) return text

        TCO.find(text)?.let { tco ->
            val (finalUrl, body) = httpGetFollow(tco.value)
            TWEET_URL.find(finalUrl)?.let { return it.groupValues[2] }
            TWEET_URL.find(body)?.let { return it.groupValues[2] }
            OG_URL.find(body)?.let { m ->
                TWEET_URL.find(m.groupValues[1])?.let { return it.groupValues[2] }
            }
            CANONICAL.find(body)?.let { m ->
                TWEET_URL.find(m.groupValues[1])?.let { return it.groupValues[2] }
            }
            throw ParseException("t.co 短链没跳转到推文（可能已失效），请直接从 X 复制帖子链接")
        }
        throw ParseException("没找到推文链接（要形如 x.com/xxx/status/123456 或 x.com/i/web/status/123456）")
    }

    // ---------------------------------------------------------------- 网络

    /** 发 GET，自动跟随重定向 */
    private fun httpGetFollow(urlStr: String, timeoutMs: Int = 20000): Pair<String, String> =
        getOnce(urlStr, timeoutMs, useProxy = false)

    private fun getOnce(urlStr: String, timeoutMs: Int, useProxy: Boolean): Pair<String, String> {
        val t0 = System.currentTimeMillis()
        var current = urlStr
        var hops = 0
        while (true) {
            val conn = NetConfig.open(current, useProxy) as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 8000
            conn.readTimeout = timeoutMs
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("User-Agent", UA)
            conn.setRequestProperty("Accept", "application/json,text/html;q=0.9,*/*;q=0.8")
            conn.setRequestProperty("Accept-Language", "en-US,en;q=0.9,zh-CN;q=0.8")

            val code = conn.responseCode
            if (code in 300..399 && hops < 6) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) throw ParseException("HTTP $code 无跳转地址")
                current = if (loc.startsWith("http")) loc else URL(URL(current), loc).toString()
                hops++
                continue
            }
            if (code !in 200..299) {
                val err = try {
                    conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                } catch (e: Exception) {
                    ""
                }
                conn.disconnect()
                Log.w("HTTP", "GET $current -> $code (跳转${hops}次) ${err.take(120)}")
                if (code == 404) throw ParseException("推文不存在或已删除（404）")
                if (code == 401 || code == 403) throw ParseException("推文受限或无权限访问（$code）")
                throw ParseException("HTTP $code")
            }
            val body = conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            conn.disconnect()
            Log.i(
                "HTTP",
                "GET $current -> 200 ${body.length}B ${System.currentTimeMillis() - t0}ms 跳转${hops}次"
            )
            return current to body
        }
    }

    private fun httpGet(urlStr: String, timeoutMs: Int = 20000): String =
        httpGetFollow(urlStr, timeoutMs).second

    // ---------------------------------------------------------------- 解析

    /**
     * 解析一条推文：FxTwitter v2 → FxTwitter v1 → vxTwitter 依次兜底。
     * quality 只影响视频选哪档 mp4；图片一律取 name=orig 原图。
     */
    fun fetch(id: String, quality: Quality = Quality.BEST): TweetResult {
        val errors = mutableListOf<String>()
        val t0 = System.currentTimeMillis()

        // 1) fxtwitter v2（主）
        try {
            val r = parseFx(httpGet(FX_STATUS_V2 + id), quality, v1 = false)
            logOk(id, "fxtwitter-v2", quality, r, t0)
            return r
        } catch (e: Exception) {
            errors += "fx2: ${e.message}"
            Log.w("Parse", "id=$id fxtwitter-v2 失败: ${e.message}")
        }

        // 2) fxtwitter v1（接口字段更稳，v2 抖动/改版时兜底）
        try {
            val r = parseFx(httpGet(FX_STATUS_V1 + id), quality, v1 = true)
            logOk(id, "fxtwitter-v1", quality, r, t0)
            return r
        } catch (e: Exception) {
            errors += "fx1: ${e.message}"
            Log.w("Parse", "id=$id fxtwitter-v1 失败: ${e.message}")
        }

        // 3) vxtwitter（部分网络可用）
        try {
            val r = parseVx(httpGet(VX_STATUS + id))
            logOk(id, "vxtwitter", quality, r, t0)
            return r
        } catch (e: Exception) {
            errors += "vx: ${e.message}"
            Log.w("Parse", "id=$id vxtwitter 失败: ${e.message}")
        }

        Log.e("Parse", "id=$id 所有解析源都失败 -> ${errors.joinToString(" | ")}")
        throw ParseException("解析失败（请检查网络或代理；${errors.firstOrNull() ?: "接口无响应"}）")
    }

    private fun logOk(id: String, src: String, quality: Quality, r: TweetResult, t0: Long) {
        Log.i(
            "Parse",
            "id=$id $src 成功 画质=${quality.label} 媒体=${r.media.size} " +
                "种类=${r.media.joinToString(",") { it.kind }} 用时=${System.currentTimeMillis() - t0}ms"
        )
    }

    /** 兼容 fxtwitter v2（status 字段）与 v1（tweet 字段，带 code=200） */
    private fun parseFx(body: String, quality: Quality, v1: Boolean): TweetResult {
        val root = JSONObject(body)
        val st: JSONObject
        if (v1) {
            val code = root.optInt("code", 0)
            if (code != 200) {
                throw ParseException("code=$code ${root.optString("message").take(40)}".trim())
            }
            st = root.optJSONObject("tweet") ?: root.optJSONObject("status")
                ?: throw ParseException("缺少 tweet")
        } else {
            // v2 正常带 code=200；个别镜像/缓存响应没有 code，按存在才校验处理
            if (root.has("code") && root.optInt("code", 200) != 200) {
                throw ParseException("code=${root.optInt("code")} ${root.optString("message").take(40)}".trim())
            }
            st = root.optJSONObject("status") ?: root.optJSONObject("tweet")
                ?: throw ParseException("缺少 status")
        }
        val author = st.optJSONObject("author")
        val urlInResult = st.optString("url")

        val items = mutableListOf<MediaItem>()
        appendMedia(items, st.optJSONObject("media"), quality)

        // 主推没有媒体时，尝试取引用推文（quote）里的媒体
        if (items.isEmpty()) {
            val quote = st.optJSONObject("quote")
                ?: root.optJSONObject("quote")
                ?: st.optJSONObject("quoted_status")
            appendMedia(items, quote?.optJSONObject("media"), quality)
        }

        val deduped = items.distinctBy { it.url }
        var handle = author?.optString("screen_name").orEmpty()
        if (handle.isBlank()) {
            handle = Regex("""(?:x|twitter)\.com/([A-Za-z0-9_]{1,20})/status""")
                .find(urlInResult)?.groupValues?.get(1).orEmpty()
        }
        val name = author?.optString("name").orEmpty().ifBlank { handle }
        return TweetResult(
            id = st.optString("id").ifBlank { Regex("""/status(?:es)?/(\d+)""").find(urlInResult)?.groupValues?.get(1).orEmpty() },
            authorName = name,
            handle = handle.ifBlank { "unknown" },
            avatar = author?.optString("avatar_url")?.ifBlank { null },
            text = st.optString("text").orEmpty(),
            date = st.optString("created_at").orEmpty(),
            media = deduped
        )
    }

    /** 解析 media.all（v2/v1 同构） */
    private fun appendMedia(out: MutableList<MediaItem>, media: JSONObject?, quality: Quality) {
        if (media == null) return
        val arr = media.optJSONArray("all")
            ?: media.optJSONArray("videos")?.let { v ->
                // 兼容只有 videos/photos 的极老响应：用 photos 兜底，videos 单独拼
                media.optJSONArray("photos") ?: v
            }
        if (arr == null) return
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val type = o.optString("type", "photo").lowercase()
            val rawUrl = o.optString("url")
            if (rawUrl.isBlank()) continue
            val thumb = o.optString("thumbnail_url").ifBlank { null }
            val w = o.optInt("width")
            val h = o.optInt("height")
            val dur = (o.optDouble("duration", 0.0) * 1000).toLong()
            when (type) {
                "video", "gif" -> {
                    val mp4 = pickMp4(o, quality)
                    if (mp4.isNotBlank()) {
                        out += MediaItem(if (type == "gif") "gif" else "video", mp4, thumb, w, h, dur)
                    }
                }
                else -> out += MediaItem("photo", origPhoto(rawUrl), thumb, w, h, 0)
            }
        }
    }

    /**
     * 从 formats[] 里挑一档 mp4：
     * 先按画质上限过滤（URL 里带 /1280x720/ 这种），再取码率最高的。
     * BEST 的上限是 Int.MAX_VALUE，等于不设限；没有可用的 mp4 时退回 url 字段。
     */
    private fun pickMp4(o: JSONObject, quality: Quality): String {
        val fallback = o.optString("url").let { if (it.contains(".m3u8", ignoreCase = true)) "" else it }
        val fmts = o.optJSONArray("formats") ?: return fallback
        var bestUrl = ""
        var bestBitrate = -1L
        var bestHeight = -1
        for (j in 0 until fmts.length()) {
            val f = fmts.optJSONObject(j) ?: continue
            if (!"mp4".equals(f.optString("container"), true)) continue
            val u = f.optString("url")
            if (u.isBlank()) continue
            val h = HEIGHT_IN_URL.find(u)?.groupValues?.get(2)?.toIntOrNull() ?: 0
            if (quality.maxHeight != Int.MAX_VALUE && h > quality.maxHeight) continue
            val br = f.optLong("bitrate", 0L)
            if (br > bestBitrate || (br == bestBitrate && h > bestHeight)) {
                bestBitrate = br
                bestHeight = h
                bestUrl = u
            }
        }
        return if (bestUrl.isNotBlank()) bestUrl else fallback
    }

    private val HEIGHT_IN_URL = Regex("""/(\d+)x(\d+)/""")

    private fun parseVx(body: String): TweetResult {
        val o = JSONObject(body)
        val items = mutableListOf<MediaItem>()
        val ext = o.optJSONArray("media_extended")
        if (ext != null) {
            for (i in 0 until ext.length()) {
                val m = ext.optJSONObject(i) ?: continue
                val t = m.optString("type", "image").lowercase()
                val kind = when (t) {
                    "video" -> "video"
                    "gif" -> "gif"
                    else -> "photo"
                }
                var u = m.optString("url")
                if (u.isBlank()) continue
                if (kind == "photo") u = origPhoto(u)
                val thumb = m.optString("thumbnail_url").ifBlank { null }
                val size = m.optInt("size")
                val dur = m.optLong("duration_millis", 0L)
                items += MediaItem(kind, u, thumb, if (kind == "photo") size else 0, 0, dur)
            }
        } else {
            val urls = o.optJSONArray("mediaURLs")
            if (urls != null) {
                for (i in 0 until urls.length()) {
                    val u = urls.optString(i)
                    if (u.isNotBlank()) items += MediaItem("photo", origPhoto(u), null, 0, 0, 0)
                }
            }
        }
        val handle = o.optString("user_screen_name")
        return TweetResult(
            id = o.optString("tweetID"),
            authorName = o.optString("user_name").ifBlank { handle },
            handle = handle.ifBlank { "unknown" },
            avatar = o.optString("user_profile_image_url").ifBlank { null },
            text = o.optString("text"),
            date = o.optString("date"),
            media = items.distinctBy { it.url }
        )
    }

    /** 图片统一取原图（pbs.twimg.com 加 name=orig） */
    private fun origPhoto(u: String): String {
        val clean = u.substringBefore("?")
        return if (clean.contains("pbs.twimg.com")) "$clean?name=orig" else clean
    }
}
