package com.slideindex.app.widget.component.carrier

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.slideindex.app.R
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 中国移动 H5 协议客户端（基于 `shiranzby/ChinaMobileMonitor/chinamobile.py`）。
 *
 * 真实接口结构：
 * - `getMainPlan`: `object.resultData.curPlanName`
 * - `getNewMarginInfo`: `data.resultData.planRemianFlowInfo`（含 `planRemian` / `directionalFlowInfo` /
 *   `otherRemian` / `totalInfo`，字段 `usedNum` / `remainNum` / `sumNum` / `unit`；注意移动接口拼写 `Remian`）
 *   以及 `planRemianVoiceInfo` / `planRemianMSGInfo`
 * - `fareBalance` / `accountFeeBalanceQuery`: `data.realFeeQryRsp.curFeeTotal` / `realFee`
 */
object MobileClient {
    private const val TAG = "CarrierMobile"
    const val LOGIN_URL = "https://wx.10086.cn/website/bind/bindAccount/new"
    const val HOME_URL = "https://wx.10086.cn/website/spa/main/newHome"

    private const val AES_KEY = "1234123412ABCDEF"
    private const val AES_IV = "ABCDEF1234123412"
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    fun aesDecryptHexIfNeeded(raw: String): String {
        val text = raw.trim()
        if (text.length < 32 || text.startsWith("{") || text.startsWith("[")) return text
        if (!text.take(32).all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return text
        return runCatching {
            val bytes = ByteArray(text.length / 2) { i ->
                text.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(AES_KEY.toByteArray(Charsets.UTF_8), "AES"),
                IvParameterSpec(AES_IV.toByteArray(Charsets.UTF_8)),
            )
            String(cipher.doFinal(bytes), Charsets.UTF_8)
        }.getOrDefault(text)
    }

    fun fetch(
        context: Context,
        account: CarrierAccount,
        existingCache: CarrierUsageSnapshot? = null,
    ): CarrierRefreshResult {
        val cookie = account.mobileCookies.trim()
        if (cookie.isBlank()) {
            return CarrierRefreshResult.AuthExpired(context.getString(R.string.carrier_error_mobile_missing_login))
        }
        return runCatching {
            val mainPlanJson = fetchJsonWithCookie(
                url = "https://wx.10086.cn/website/serviceMargin/getMainPlan?t=${System.currentTimeMillis()}",
                cookie = cookie,
            )
            val marginJson = account.mobileMarginUrl.takeIf { it.startsWith("http") }?.let { url ->
                runCatching { fetchMarginJson(context, url, cookie, account.mobileMarginBody) }.getOrNull()
            } ?: runCatching { fetchMarginViaWebView(context, cookie) }.getOrNull()
            val balanceJson = account.mobileBalanceUrl.takeIf { it.startsWith("http") }?.let { url ->
                runCatching { fetchJsonWithCookie(url, cookie) }.getOrNull()
            }
            val parsed = parseResponses(
                mainPlanJson = mainPlanJson,
                marginJson = marginJson,
                fareBalanceJson = balanceJson,
                pageText = "",
                phone = account.phone,
            )
            val hasFreshData = parsed.planName.isNotBlank() ||
                parsed.balanceYuan != null ||
                parsed.monthFeeYuan != null ||
                parsed.flowTotalGb != null ||
                parsed.voiceTotalMin != null ||
                parsed.smsTotal != null
            if (!hasFreshData) {
                Log.w(
                    TAG,
                    "no fresh mobile data fetched (marginUrl=${account.mobileMarginUrl.isNotBlank()} balanceUrl=${account.mobileBalanceUrl.isNotBlank()})",
                )
                return CarrierRefreshResult.AuthExpired(
                    context.getString(R.string.carrier_error_mobile_parse),
                )
            }
            val merged = mergeWithCache(parsed, existingCache)
            CarrierRefreshResult.Success(merged)
        }.getOrElse {
            Log.w(TAG, "fetch failed", it)
            CarrierRefreshResult.Failure(
                CarrierError.NETWORK,
                it.message ?: context.getString(R.string.carrier_error_mobile_query_failed),
            )
        }
    }

    private fun fetchMarginJson(
        context: Context,
        url: String,
        cookie: String,
        capturedBody: String,
    ): JSONObject? {
        // 新版移动 uniApi/getNewMarginInfo 强制校验前端 JS 动态请求头，
        // 直接走离屏 WebView 触发官方页面请求，避免每次先发无意义的 400 非法请求。
        if (url.contains("uniApi/getNewMarginInfo")) {
            return fetchMarginViaWebView(context, cookie)
        }
        val body = capturedBody.takeIf { it.isNotBlank() } ?: ""
        val postResult = fetchJsonWithCookie(url, cookie, postJsonBody = body)
        if (postResult != null && postResult.optInt("status", 200) < 400) return postResult
        return fetchMarginViaWebView(context, cookie)
    }

    /**
     * 离屏 WebView 兜底：带上已存 Cookie 打开 `newHome`，让移动页面自己的 JS
     * 计算最新的 csrf-token 与动态风控头，拦截 `getNewMarginInfo` 响应后立刻销毁 WebView。
     */
    @SuppressLint("SetJavaScriptEnabled")
    private fun fetchMarginViaWebView(context: Context, cookie: String): JSONObject? {
        val appContext = context.applicationContext
        val mainHandler = Handler(Looper.getMainLooper())
        val resultRef = AtomicReference<JSONObject?>(null)
        val latch = CountDownLatch(1)
        val webViewRef = AtomicReference<WebView?>(null)
        val finished = java.util.concurrent.atomic.AtomicBoolean(false)

        val hookScript = """
            (function() {
              if (window.__xgMarginOnlyHooked) return;
              window.__xgMarginOnlyHooked = true;
              function match(u) { return u && u.indexOf('getNewMarginInfo') >= 0; }
              const origFetch = window.fetch;
              if (origFetch) {
                window.fetch = async function(...args) {
                  const resp = await origFetch.apply(this, args);
                  try {
                    const rawUrl = typeof args[0] === 'string' ? args[0] : (args[0] && args[0].url) || '';
                    if (match(rawUrl)) {
                      resp.clone().text().then(t => window.XGestureMargin.onCaptured(t));
                    }
                  } catch (e) {}
                  return resp;
                };
              }
              const origOpen = XMLHttpRequest.prototype.open;
              XMLHttpRequest.prototype.open = function(method, url) {
                this.__xgUrl = url || '';
                return origOpen.apply(this, arguments);
              };
              const origSend = XMLHttpRequest.prototype.send;
              XMLHttpRequest.prototype.send = function() {
                const self = this;
                self.addEventListener('load', function() {
                  try {
                    if (match(self.__xgUrl) && self.responseText) {
                      window.XGestureMargin.onCaptured(self.responseText);
                    }
                  } catch (e) {}
                });
                return origSend.apply(this, arguments);
              };
            })();
        """.trimIndent()

        fun complete(json: JSONObject?) {
            if (!finished.compareAndSet(false, true)) return
            resultRef.set(json)
            latch.countDown()
        }

        mainHandler.post {
            runCatching {
                val cm = CookieManager.getInstance()
                cm.setAcceptCookie(true)
                cookie.split(";").forEach { part ->
                    val trimmed = part.trim()
                    if (trimmed.isNotEmpty()) {
                        cm.setCookie("https://wx.10086.cn", trimmed)
                    }
                }
                cm.flush()

                val wv = WebView(appContext).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    cm.setAcceptThirdPartyCookies(this, true)
                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun onCaptured(payload: String) {
                                val decoded = aesDecryptHexIfNeeded(payload)
                                val json = runCatching { JSONObject(decoded) }.getOrNull()
                                if (json != null && json.optInt("status", 200) < 400) {
                                    Log.d(TAG, "webview captured getNewMarginInfo len=${decoded.length}")
                                    complete(json)
                                }
                            }
                        },
                        "XGestureMargin",
                    )
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            view?.evaluateJavascript(hookScript, null)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            view?.evaluateJavascript(hookScript, null)
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean = false
                    }
                    loadUrl(HOME_URL)
                }
                webViewRef.set(wv)
            }.onFailure {
                Log.w(TAG, "webview margin fetch init failed", it)
                complete(null)
            }
        }

        val completed = runCatching { latch.await(12, TimeUnit.SECONDS) }.getOrDefault(false)
        if (!completed) {
            Log.d(TAG, "webview margin fetch timed out")
        }
        mainHandler.post {
            webViewRef.getAndSet(null)?.let { wv ->
                runCatching {
                    wv.stopLoading()
                    wv.removeJavascriptInterface("XGestureMargin")
                    wv.destroy()
                }
            }
        }
        return resultRef.get()
    }

    private fun fetchJsonWithCookie(
        url: String,
        cookie: String,
        postJsonBody: String? = null,
    ): JSONObject? {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Accept", "application/json, text/plain, */*")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Referer", HOME_URL)
            .header("Cookie", cookie)
        val req = if (postJsonBody != null) {
            builder
                .header("Origin", "https://wx.10086.cn")
                .post(postJsonBody.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .build()
        } else {
            builder.get().build()
        }
        val method = if (postJsonBody != null) "POST" else "GET"
        client.newCall(req).execute().use { resp ->
            val raw = resp.body.string()
            val decoded = aesDecryptHexIfNeeded(raw)
            val bodyLen = postJsonBody?.length ?: 0
            Log.d(TAG, "$method ${url.substringBefore('?')} status=${resp.code} bodyLen=$bodyLen preview=${decoded.take(140)}")
            if (!decoded.trimStart().startsWith("{")) return null
            return JSONObject(decoded)
        }
    }

    private fun mergeWithCache(fresh: CarrierUsageSnapshot, cached: CarrierUsageSnapshot?): CarrierUsageSnapshot {
        if (cached == null) return fresh
        return fresh.copy(
            phone = fresh.phone.ifBlank { cached.phone },
            planName = fresh.planName.ifBlank { cached.planName },
            balanceYuan = fresh.balanceYuan ?: cached.balanceYuan,
            monthFeeYuan = fresh.monthFeeYuan ?: cached.monthFeeYuan,
            oweYuan = fresh.oweYuan ?: cached.oweYuan,
            flowTotalGb = fresh.flowTotalGb ?: cached.flowTotalGb,
            flowUsedGb = fresh.flowUsedGb ?: cached.flowUsedGb,
            flowRemainGb = fresh.flowRemainGb ?: cached.flowRemainGb,
            commonTotalGb = fresh.commonTotalGb ?: cached.commonTotalGb,
            commonUsedGb = fresh.commonUsedGb ?: cached.commonUsedGb,
            commonRemainGb = fresh.commonRemainGb ?: cached.commonRemainGb,
            specialTotalGb = fresh.specialTotalGb ?: cached.specialTotalGb,
            specialUsedGb = fresh.specialUsedGb ?: cached.specialUsedGb,
            specialRemainGb = fresh.specialRemainGb ?: cached.specialRemainGb,
            voiceTotalMin = fresh.voiceTotalMin ?: cached.voiceTotalMin,
            voiceUsedMin = fresh.voiceUsedMin ?: cached.voiceUsedMin,
            voiceRemainMin = fresh.voiceRemainMin ?: cached.voiceRemainMin,
            smsTotal = fresh.smsTotal ?: cached.smsTotal,
            smsUsed = fresh.smsUsed ?: cached.smsUsed,
            smsRemain = fresh.smsRemain ?: cached.smsRemain,
            packages = fresh.packages.ifEmpty { cached.packages },
        )
    }

    fun parseResponses(
        mainPlanJson: JSONObject?,
        marginJson: JSONObject? = null,
        fareBalanceJson: JSONObject? = null,
        pageText: String = "",
        phone: String = "",
    ): CarrierUsageSnapshot {
        // 1. 话费余额 / 实时费用
        var balanceYuan: Double? = null
        var monthFeeYuan: Double? = null
        if (fareBalanceJson != null) {
            val data = fareBalanceJson.optJSONObject("data")
            val feeRsp = data?.optJSONObject("realFeeQryRsp") ?: data
            balanceYuan = feeRsp?.optString("curFeeTotal")
                ?.ifBlank { feeRsp.optString("balance") }
                ?.toDoubleOrNull()
            monthFeeYuan = feeRsp?.optString("realFee")
                ?.ifBlank { feeRsp.optString("curFee") }
                ?.toDoubleOrNull()
        }
        if (balanceYuan == null && pageText.isNotBlank()) {
            balanceYuan = extractBalanceFromText(pageText)
        }

        // 2. 套餐名（getMainPlan: object.resultData.curPlanName）
        val planName = mainPlanJson?.optJSONObject("object")
            ?.optJSONObject("resultData")
            ?.optString("curPlanName")
            ?.takeIf { it.isNotBlank() }
            ?: mainPlanJson?.optJSONObject("data")
                ?.optJSONObject("resultData")
                ?.optString("curPlanName")
                ?.takeIf { it.isNotBlank() }
            ?: mainPlanJson?.optJSONObject("data")
                ?.optString("curPlanName")
                ?.takeIf { it.isNotBlank() }
            ?: ""

        // 3. 流量 / 语音 / 短信（getNewMarginInfo: data.resultData.planRemian*Info）
        var commonUsedGb: Double? = null
        var commonRemainGb: Double? = null
        var commonTotalGb: Double? = null
        var specialUsedGb: Double? = null
        var specialRemainGb: Double? = null
        var specialTotalGb: Double? = null
        var totalUsedGb: Double? = null
        var totalRemainGb: Double? = null
        var totalAllGb: Double? = null
        var voiceUsedMin: Int? = null
        var voiceRemainMin: Int? = null
        var voiceTotalMin: Int? = null
        var smsUsed: Int? = null
        var smsRemain: Int? = null
        var smsTotal: Int? = null

        val rd = marginJson?.optJSONObject("data")?.optJSONObject("resultData")
            ?: marginJson?.optJSONObject("object")?.optJSONObject("resultData")
        if (rd != null) {
            val flow = rd.optJSONObject("planRemianFlowInfo")
            if (flow != null) {
                extractFlowItem(flow.optJSONObject("planRemian"))?.let { (u, r, t) ->
                    commonUsedGb = u
                    commonRemainGb = r
                    commonTotalGb = t
                }
                extractFlowItem(flow.optJSONObject("directionalFlowInfo"))?.let { (u, r, t) ->
                    specialUsedGb = u
                    specialRemainGb = r
                    specialTotalGb = t
                }
                extractFlowItem(flow.optJSONObject("totalInfo"))?.let { (u, r, t) ->
                    totalUsedGb = u
                    totalRemainGb = r
                    totalAllGb = t
                }
            }
            val voice = rd.optJSONObject("planRemianVoiceInfo")
            if (voice != null) {
                val target = voice.optJSONObject("totalInfo") ?: voice.optJSONObject("planRemian")
                if (target != null) {
                    voiceUsedMin = target.optString("usedNum").toDoubleOrNull()?.toInt()
                    voiceRemainMin = target.optString("remainNum").toDoubleOrNull()?.toInt()
                    voiceTotalMin = target.optString("sumNum").toDoubleOrNull()?.toInt()
                }
            }
            val sms = rd.optJSONObject("planRemianMSGInfo")
            if (sms != null) {
                val target = sms.optJSONObject("totalInfo") ?: sms.optJSONObject("notePlanRemian")
                if (target != null) {
                    smsUsed = target.optString("usedNum").toDoubleOrNull()?.toInt()
                    smsRemain = target.optString("remainNum").toDoubleOrNull()?.toInt()
                    smsTotal = target.optString("sumNum").toDoubleOrNull()?.toInt()
                }
            }
        }

        if (totalAllGb == null && (commonTotalGb != null || specialTotalGb != null)) {
            totalAllGb = (commonTotalGb ?: 0.0) + (specialTotalGb ?: 0.0)
            totalUsedGb = (commonUsedGb ?: 0.0) + (specialUsedGb ?: 0.0)
            totalRemainGb = (commonRemainGb ?: 0.0) + (specialRemainGb ?: 0.0)
        }

        val totalAllGbFinal = totalAllGb
        Log.d(
            TAG,
            "parseResponses plan='$planName' balance=$balanceYuan monthFee=$monthFeeYuan " +
                "flowTotal=$totalAllGbFinal common=$commonTotalGb special=$specialTotalGb " +
                "voice=$voiceTotalMin sms=$smsTotal",
        )

        return CarrierUsageSnapshot(
            carrierType = CarrierType.MOBILE,
            phone = phone,
            planName = planName,
            balanceYuan = balanceYuan,
            monthFeeYuan = monthFeeYuan,
            flowTotalGb = totalAllGb,
            flowUsedGb = totalUsedGb,
            flowRemainGb = totalRemainGb,
            commonTotalGb = commonTotalGb,
            commonUsedGb = commonUsedGb,
            commonRemainGb = commonRemainGb,
            specialTotalGb = specialTotalGb,
            specialUsedGb = specialUsedGb,
            specialRemainGb = specialRemainGb,
            voiceTotalMin = voiceTotalMin,
            voiceUsedMin = voiceUsedMin,
            voiceRemainMin = voiceRemainMin,
            smsTotal = smsTotal,
            smsUsed = smsUsed,
            smsRemain = smsRemain,
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    private fun extractFlowItem(raw: JSONObject?): Triple<Double, Double, Double>? {
        if (raw == null) return null
        val unit = raw.optString("unit", "04")
        val used = raw.optString("usedNum").toDoubleOrNull() ?: return null
        val remain = raw.optString("remainNum").toDoubleOrNull() ?: 0.0
        val total = raw.optString("sumNum").toDoubleOrNull() ?: (used + remain)
        val factor = when (unit) {
            "03" -> 1.0 / 1024.0
            else -> 1.0
        }
        return Triple(used * factor, remain * factor, total * factor)
    }

    private fun extractBalanceFromText(text: String): Double? {
        val m1 = Regex("话费余额\\s*\\n?\\s*(\\d+\\.\\d{2})\\s*元").find(text) // i18n-ignore protocol response matcher
        if (m1 != null) return m1.groupValues[1].toDoubleOrNull()
        val m2 = Regex("(\\d+\\.\\d{2})\\s*元\\s*\\n?\\s*话费余额").find(text) // i18n-ignore protocol response matcher
        if (m2 != null) return m2.groupValues[1].toDoubleOrNull()
        return null
    }
}
