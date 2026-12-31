package com.yg.xdl

/**
 * 按链接**自动识别**平台并分发解析。
 * 用户不需要手动选平台——粘什么链接就认什么。以 X（Twitter）为主，兼顾哔哩哔哩。
 */
object Parser {

    private val BV_RE = Regex("""BV[0-9A-Za-z]{10}""")
    private val X_ID_RE = Regex("""^\d{15,25}$""")

    /** 只做判断，不联网 */
    fun detect(raw: String): Platform {
        val t = raw.trim()
        if (t.isEmpty()) throw ParseException("先粘贴一条链接")
        val lower = t.lowercase()
        return when {
            lower.contains("bilibili.com") || lower.contains("b23.tv") -> Platform.BILIBILI
            // X 链接 / t.co 短链 / 纯推文 ID 优先于其它特征（分享文案里可能混有其它字符）
            XParser.looksLikeX(t) || lower.contains("x.com/") || lower.contains("twitter.com/") ||
                lower.contains("fxtwitter.com/") || lower.contains("vxtwitter.com/") ||
                lower.contains("fixupx.com/") || X_ID_RE.matches(t) -> Platform.X
            BV_RE.containsMatchIn(t) -> Platform.BILIBILI
            lower.contains("douyin.com") || lower.contains("iesdouyin.com") -> Platform.DOUYIN
            lower.contains("kuaishou.com") -> Platform.KUAISHOU
            else -> throw ParseException("认不出这个链接（目前支持 X（Twitter）和哔哩哔哩）")
        }
    }

    fun parse(raw: String, quality: Quality): TweetResult {
        return when (val p = detect(raw)) {
            Platform.X -> XParser.fetch(XParser.extractId(raw), quality)
            Platform.BILIBILI -> BiliParser.fetch(BiliParser.extractId(raw), quality)
            else -> throw ParseException("${p.label} 还没接（接口调研中），先用 X 或哔哩哔哩")
        }
    }
}
