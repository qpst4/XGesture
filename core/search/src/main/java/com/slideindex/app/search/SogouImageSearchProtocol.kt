package com.slideindex.app.search

import java.net.URLEncoder
import java.util.regex.Pattern

/**
 * 搜狗识图的接口约定。
 *
 * 上传前要先从首页 HTML 里拿 uploadToken / uuid；拿不到时使用默认 token 和随机 uuid。
 * 上传接口返回的是图片 URL 纯文本，结果页需要用这个 URL 再拼 ris 查询地址。
 *
 * 这些细节同时被「以图搜图微件」和「聚合图片搜索面板」使用，集中在这里避免两边漂移。
 */
object SogouImageSearchProtocol {

    const val HOME_URL = "https://pic.sogou.com/"
    const val UPLOAD_URL = "https://pic.sogou.com/pic/upload_pic.jsp"
    const val RESULT_URL = "https://pic.sogou.com/ris"

    const val DEFAULT_UPLOAD_TOKEN = "3dd0f65bb848429af2df7af5f393da34"
    const val DESKTOP_CHROME_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val uploadTokenPattern = Pattern.compile("\"uploadToken\"\\s*:\\s*\"([^\"]+)\"")
    private val uuidPattern = Pattern.compile("\"uuid\"\\s*:\\s*\"([^\"]+)\"")

    data class UploadAuth(val token: String, val uuid: String)

    /** 从首页 HTML 解析上传凭证；某一项缺失时分别回退到调用方给的默认值。 */
    fun extractAuth(
        html: String,
        fallbackToken: String = DEFAULT_UPLOAD_TOKEN,
        fallbackUuid: String,
    ): UploadAuth {
        val token = uploadTokenPattern.matcher(html).let { matcher ->
            if (matcher.find()) matcher.group(1).orEmpty().ifBlank { fallbackToken } else fallbackToken
        }
        val uuid = uuidPattern.matcher(html).let { matcher ->
            if (matcher.find()) matcher.group(1).orEmpty().ifBlank { fallbackUuid } else fallbackUuid
        }
        return UploadAuth(token = token, uuid = uuid)
    }

    fun uploadUrl(uuid: String): String = "$UPLOAD_URL?uuid=${urlEncode(uuid)}"

    fun resultUrl(uploadedImageUrl: String): String =
        "$RESULT_URL?query=${urlEncode(uploadedImageUrl)}&flag=1&drag=0"

    fun apiUrls(uploadedImageUrl: String): List<String> {
        val encodedQuery = urlEncode(uploadedImageUrl)
        return listOf(
            "https://pic.sogou.com/risapi/pc/sim?query=$encodedQuery&start=0&plevel=-1",
            "https://pic.sogou.com/risapi/pc/ris?query=$encodedQuery&start=0&plevel=-1&dm=0",
        )
    }

    private fun urlEncode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())
}
