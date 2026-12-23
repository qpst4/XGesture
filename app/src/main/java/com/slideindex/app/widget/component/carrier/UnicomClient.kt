package com.slideindex.app.widget.component.carrier

import android.content.Context
import android.util.Base64
import android.util.Log
import com.slideindex.app.R
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import kotlin.random.Random

/** 中国联通 5 步短信登录会话（对齐 `Shaobor/Shaobo-Pocket-Carrier/api/unicom.py` 与一墨逆向规格）。 */
data class UnicomLoginSession(
    val phone: String,
    val deviceId: String,
    val mobileHex: String,
    val encryptKey: String,
    val captchaAppId: String,
    val resultToken: String = "",
    val cookies: Map<String, String> = emptyMap(),
)

/**
 * 中国联通掌厅 H5 协议客户端（对齐 `D:\Downloads\yimo-re\parts\10-protocol-carrier-news.md`
 * 与 `Shaobor/Shaobo-Pocket-Carrier/api/unicom.py`）。
 *
 * 登录链路（5 步，用户手滑官方腾讯滑块）：
 * 1. `sendRadomNum.htm` 触发风控拿到 `mobileHex`
 * 2. `/login-web/v1/safeInfo/getKey` 协商会话 `encrypt-key`
 * 3. 官方腾讯滑块 (`TCAPTCHA_APPID = 195809716`) → `validateTencentCaptcha` 换 `resultToken`
 * 4. `/login-web/v1/sms/createSms`（失败回退 `sendRadomNum.htm`）下发短信验证码
 * 5. `radomLogin.htm` 登录换 `token_online` + `desmobile` → `onLine.htm` 建立会话
 *
 * 查询主链路（无 sign/nonce，靠 10 个设备字段 + UA/Origin/Referer + Cookie）：
 * 0. `onLine.htm` 保活（续期 `token_online` / `desmobile`）
 * 1. `queryUserInfoSeven` (GET)
 * 2. `accountBalancenew.htm` (POST form)
 * 3. `queryOcsPackageFlowLeftContentRevisedInJune` (POST form，手工 Cookie 头)
 * 4. `myInformationForMine` (POST empty form，`token_online`/`desmobile` 走请求头)
 */
object UnicomClient {
    private const val TAG = "CarrierUnicom"
    const val BASE_WEB = "https://m.client.10010.com/login-web"
    const val BASE_M = "https://m.client.10010.com"
    const val TCAPTCHA_APPID = "195809716"
    const val CAPTCHA_BASE_URL = "https://img.client.10010.com"

    private const val UA_MAIN = "ChinaUnicom4.x/13.1 CFNetwork/1410 iOS/17.0 unicom{version:iphone_c@13.1000}"
    private const val UA_FLOW =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 18_7 like Mac OS X) AppleWebKit/605.1.15 " +
            "(KHTML, like Gecko)  unicom{version:iphone_c@13.0100};ltst;OSVersion/26.1"
    private const val ORIGIN_IMG = "https://imgxx.client.10010.com"
    private const val ORIGIN_LOGIN = "https://img.client.10010.com"
    private const val REFERER_LOGIN = "https://img.client.10010.com/loginRisk/index.html"
    private const val REFERER_FEE = "https://imgxx.client.10010.com/shengyuhuafei2/index.html"
    private const val REFERER_FLOW = "https://imgxx.client.10010.com/yuliangchaxunsf/index.html"
    private const val VERSION = "iphone_c@13.1000"

    private const val LOGIN_RSA_PUB_B64 =
        "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDc+CZK9bBA9IU+gZUOc6FUGu7yO" +
            "9WpTNB0PzmgFBh96Mg1WrovD1oqZ+eIF4LjvxKXGOdI79JRdve9NPhQo07+uqGQgE" +
            "4imwNnRx7PFtCRryiIEcUoavuNtuRVoBAm6qdB0SrctgaqGfLgKvZHOnwTjyNqjBUx" +
            "zMeQlEC2czEMSwIDAQAB"

    private val JSON_MEDIA_TYPE = "application/json; charset=UTF-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private fun rsaEncryptBase64(plain: String, pubKeyB64: String): String {
        val keyBytes = Base64.decode(pubKeyB64, Base64.DEFAULT)
        val pubKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(keyBytes))
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, pubKey)
        return Base64.encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    private fun rsaOld(value: String): String =
        URLEncoder.encode(rsaEncryptBase64(value, LOGIN_RSA_PUB_B64), "UTF-8")

    private fun randomAesKey16(): String {
        val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
        return buildString(16) {
            repeat(16) { append(chars[Random.nextInt(chars.length)]) }
        }
    }

    private fun stripPem(pemOrB64: String): String = pemOrB64
        .replace("-----BEGIN PUBLIC KEY-----", "")
        .replace("-----END PUBLIC KEY-----", "")
        .replace("\\s".toRegex(), "")

    private fun buildCookieJar(cookies: MutableMap<String, String>): CookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookieList: List<Cookie>) {
            cookieList.forEach { cookies[it.name] = it.value }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> =
            cookies.entries.mapNotNull { (k, v) ->
                if (k.isBlank()) null
                else Cookie.Builder().name(k).value(v).domain(url.host).path("/").build()
            }
    }

    private fun sessionClient(cookies: MutableMap<String, String>): OkHttpClient =
        client.newBuilder().cookieJar(buildCookieJar(cookies)).build()

    /** 第 1~2 步：触发风控拿到 `mobileHex` + 调用 `getKey` 协商 `encrypt-key`。 */
    fun prepareSmsSession(context: Context, phone: String): Result<UnicomLoginSession> {
        val cleanPhone = phone.trim()
        if (cleanPhone.length != 11) {
            return Result.failure(
                IllegalArgumentException(context.getString(R.string.carrier_error_unicom_phone_invalid)),
            )
        }
        return runCatching {
            val deviceId = UUID.randomUUID().toString().replace("-", "")
            val cookies = LinkedHashMap<String, String>()
            val http = sessionClient(cookies)

            // 1. sendRadomNum.htm 触发风控拿 mobileHex
            val form = FormBody.Builder().apply {
                addDeviceFields(deviceId)
                add("resultToken", "")
                add("loginCodeLen", "6")
                add("mobile", rsaOld(cleanPhone))
                add("requestLoginCurrentAccount", cleanPhone)
                add("msg_type", "")
                add("ios_open", "1")
            }.build()
            val req1 = Request.Builder()
                .url("$BASE_M/mobileService/sendRadomNum.htm")
                .header("User-Agent", UA_MAIN)
                .header("Origin", ORIGIN_LOGIN)
                .header("Referer", REFERER_LOGIN)
                .post(form)
                .build()
            val j1 = http.newCall(req1).execute().use { JSONObject(it.body.string()) }
            val mobileHex = j1.optString("mobile")
            Log.d(TAG, "triggerRisk code=${j1.optString("code")} hasMobileHex=${mobileHex.isNotBlank()}")

            // 2. getKey 协商 encrypt-key
            val req2 = Request.Builder()
                .url("$BASE_WEB/v1/safeInfo/getKey")
                .header("User-Agent", UA_MAIN)
                .header("Origin", ORIGIN_LOGIN)
                .header("Referer", REFERER_LOGIN)
                .post(JSONObject().put("scene", "login").toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            val j2 = http.newCall(req2).execute().use { JSONObject(it.body.string()) }
            val pub = j2.optJSONObject("data")?.optString("value").orEmpty()
            if (pub.isBlank()) {
                throw IllegalStateException(
                    j2.optString("desc").ifBlank { context.getString(R.string.carrier_error_unicom_key_exchange) },
                )
            }
            val aesKey = randomAesKey16()
            val encryptKey = rsaEncryptBase64(aesKey, stripPem(pub))

            UnicomLoginSession(
                phone = cleanPhone,
                deviceId = deviceId,
                mobileHex = mobileHex,
                encryptKey = encryptKey,
                captchaAppId = TCAPTCHA_APPID,
                cookies = cookies.toMap(),
            )
        }
    }

    /** 第 3~4 步：提交腾讯滑块 `ticket`/`randstr` 换 `resultToken` 并下发短信。 */
    fun submitCaptchaAndSendSms(
        context: Context,
        session: UnicomLoginSession,
        ticket: String,
        randStr: String,
    ): Result<Pair<UnicomLoginSession, String>> {
        return runCatching {
            val cookies = LinkedHashMap(session.cookies)
            val http = sessionClient(cookies)

            val payload = JSONObject().apply {
                put("seq", UUID.randomUUID().toString())
                put("captchaType", "10")
                put("mobile", session.mobileHex)
                put("ticket", ticket)
                put("randStr", randStr)
                put("imei", "imei")
            }
            val req = Request.Builder()
                .url("$BASE_WEB/v1/chartCaptcha/validateTencentCaptcha")
                .header("User-Agent", UA_MAIN)
                .header("Origin", ORIGIN_LOGIN)
                .header("Referer", REFERER_LOGIN)
                .header("encrypt-key", session.encryptKey)
                .header("scene-key", "login")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            val j = http.newCall(req).execute().use { JSONObject(it.body.string()) }
            val code = j.optString("code")
            val flag = j.optJSONObject("data")?.optString("resultFlag")
            Log.d(TAG, "validateCaptcha code=$code flag=$flag")
            if (code != "0000" || flag != "y") {
                val err = j.optString("desc").ifBlank { j.optString("message") }
                    .ifBlank { context.getString(R.string.carrier_error_unicom_slider_code, code) }
                throw IllegalStateException(err)
            }
            val resultToken = j.optJSONObject("data")?.optString("resultToken").orEmpty()

            // 方式 1：H5 /v1/sms/createSms
            var tip = context.getString(R.string.carrier_login_unicom_sms_sent_initial)
            var smsSent = false
            runCatching {
                val smsBody = JSONObject().apply {
                    put("seq", UUID.randomUUID().toString())
                    put("mobile", session.mobileHex)
                    put("resultToken", resultToken)
                }
                val smsReq = Request.Builder()
                    .url("$BASE_WEB/v1/sms/createSms")
                    .header("User-Agent", UA_MAIN)
                    .header("Origin", ORIGIN_LOGIN)
                    .header("Referer", REFERER_LOGIN)
                    .header("encrypt-key", session.encryptKey)
                    .header("scene-key", "login")
                    .post(smsBody.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                val text = http.newCall(smsReq).execute().use { it.body.string() }
                Log.d(TAG, "createSms resp=${text.take(160)}")
                val jSms = runCatching { JSONObject(text) }.getOrNull()
                val smsCode = jSms?.optString("code").orEmpty()
                if (smsCode == "0000" || smsCode == "0" ||
                    text.contains("频繁") || text.contains("拦截") || text.contains("已发送") // i18n-ignore protocol response matcher
                ) {
                    smsSent = true
                    tip = context.getString(R.string.carrier_login_unicom_sms_sent_fallback)
                }
            }

            // 方式 2：回退原生 sendRadomNum.htm
            if (!smsSent) {
                runCatching {
                    val form = FormBody.Builder().apply {
                        addDeviceFields(session.deviceId)
                        add("resultToken", resultToken)
                        add("loginCodeLen", "6")
                        add("mobile", rsaOld(session.phone))
                        add("requestLoginCurrentAccount", session.phone)
                        add("msg_type", "")
                        add("ios_open", "1")
                    }.build()
                    val r2 = Request.Builder()
                        .url("$BASE_M/mobileService/sendRadomNum.htm")
                        .header("User-Agent", UA_MAIN)
                        .header("Origin", ORIGIN_LOGIN)
                        .header("Referer", REFERER_LOGIN)
                        .post(form)
                        .build()
                    val text2 = http.newCall(r2).execute().use { it.body.string() }
                    Log.d(TAG, "sendRadomNum fallback resp=${text2.take(160)}")
                    tip = context.getString(R.string.carrier_login_unicom_sms_sent_fallback2)
                }
            }

            session.copy(resultToken = resultToken, cookies = cookies.toMap()) to tip
        }
    }

    /** 第 5 步：提交短信验证码登录 `radomLogin.htm`，并立即调 `onLine.htm` 建立会话。 */
    fun loginWithSms(context: Context, session: UnicomLoginSession, smsCode: String): Result<CarrierAccount> {
        val code = smsCode.trim()
        if (code.length < 4) {
            return Result.failure(IllegalArgumentException(context.getString(R.string.carrier_error_sms_code_required)))
        }
        return runCatching {
            val cookies = LinkedHashMap(session.cookies)
            val http = sessionClient(cookies)
            val ts = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).format(Date())
            val form = FormBody.Builder().apply {
                addDeviceFields(session.deviceId)
                add("yw_code", "")
                add("loginStyle", "0")
                add("mobile", rsaOld(session.phone))
                add("isRemberPwd", "true")
                add("password", rsaOld(code))
                add("keyVersion", "")
                add("provinceChanel", "general")
                add("voice_code", "")
                add("appId", "ChinaunicomMobileBusiness")
                add("voiceoff_flag", "1")
                add("timestamp", ts)
                add("requestLoginCurrentAccount", session.phone)
                add("loginCodeLen", "6")
            }.build()
            val req = Request.Builder()
                .url("$BASE_M/mobileService/radomLogin.htm")
                .header("User-Agent", UA_MAIN)
                .header("Origin", ORIGIN_LOGIN)
                .header("Referer", REFERER_LOGIN)
                .post(form)
                .build()
            val j = http.newCall(req).execute().use { JSONObject(it.body.string()) }
            val respCode = j.optString("code")
            var tokenOnline = j.optString("token_online")
            var desmobile = j.optString("desmobile")
            Log.d(TAG, "radomLogin code=$respCode hasToken=${tokenOnline.isNotBlank()}")
            if ((respCode != "0" && respCode != "0000") || tokenOnline.isBlank()) {
                val msg = j.optString("dsc").ifBlank { j.optString("message") }
                    .ifBlank { context.getString(R.string.carrier_error_unicom_login_code, respCode) }
                throw IllegalStateException(msg)
            }

            // 紧接着调用 onLine.htm 建立会话
            runCatching {
                val keepForm = FormBody.Builder().apply {
                    addDeviceFields(session.deviceId)
                    add("token_online", tokenOnline)
                    add("encmobile", desmobile)
                }.build()
                val keepReq = Request.Builder()
                    .url("$BASE_M/mobileService/onLine.htm")
                    .header("User-Agent", UA_MAIN)
                    .post(keepForm)
                    .build()
                val kj = http.newCall(keepReq).execute().use { JSONObject(it.body.string()) }
                if (kj.optString("code") == "0") {
                    kj.optString("token_online").takeIf { it.isNotBlank() }?.let { tokenOnline = it }
                    kj.optString("desmobile").takeIf { it.isNotBlank() }?.let { desmobile = it }
                }
            }

            CarrierAccount(
                id = "unicom_${session.phone}",
                type = CarrierType.UNICOM,
                label = context.getString(R.string.carrier_type_unicom_short),
                phone = session.phone,
                tokenOnline = tokenOnline,
                desmobile = desmobile,
                deviceId = session.deviceId,
                appCookies = cookies.toMap(),
            )
        }
    }

    fun fetch(context: Context, account: CarrierAccount): CarrierRefreshResult {
        var token = account.tokenOnline.trim()
        var desmobile = account.desmobile.trim()
        if (token.isEmpty() || desmobile.isEmpty()) {
            return CarrierRefreshResult.AuthExpired(context.getString(R.string.carrier_error_unicom_missing_login))
        }
        val deviceId = account.deviceId.ifBlank {
            UUID.randomUUID().toString().replace("-", "")
        }
        val cookieHeader = account.appCookies.entries
            .filter { it.key.isNotBlank() && it.value.isNotBlank() }
            .joinToString("; ") { "${it.key}=${it.value}" }

        var anySuccess = false
        var keepAliveOk = false
        var userInfoOk = false
        var snapshot = CarrierUsageSnapshot(
            carrierType = CarrierType.UNICOM,
            phone = account.phone,
            updatedAtMs = System.currentTimeMillis(),
        )

        // 0. 保活 onLine.htm
        runCatching {
            val form = FormBody.Builder().apply {
                addDeviceFields(deviceId)
                add("token_online", token)
                add("encmobile", desmobile)
            }.build()
            val req = Request.Builder()
                .url("$BASE_M/mobileService/onLine.htm")
                .header("User-Agent", UA_MAIN)
                .applyCookie(cookieHeader)
                .post(form)
                .build()
            val json = executeJsonWithRetry(req)
            if (json.optString("code") == "0") {
                keepAliveOk = true
                json.optString("token_online").takeIf { it.isNotBlank() }?.let { token = it }
                json.optString("desmobile").takeIf { it.isNotBlank() }?.let { desmobile = it }
            }
        }

        // 1. queryUserInfoSeven
        runCatching {
            val encodedDes = URLEncoder.encode(desmobile, "UTF-8")
            val url = "$BASE_M/mobileserviceimportant/home/queryUserInfoSeven" +
                "?desmobile=$encodedDes&version=$VERSION&showType=01"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", UA_MAIN)
                .applyCookie(cookieHeader)
                .get()
                .build()
            val json = executeJsonWithRetry(req)
            if (json.optString("code") == "Y") {
                userInfoOk = true
                anySuccess = true
                snapshot = parseUserInfoSeven(json, snapshot)
            }
        }

        // 2. accountBalancenew.htm
        runCatching {
            val form = FormBody.Builder()
                .add("version", VERSION)
                .add("desmobile", desmobile)
                .add("token_online", token)
                .build()
            val req = Request.Builder()
                .url("$BASE_M/servicequerybusiness/balancenew/accountBalancenew.htm")
                .header("User-Agent", UA_MAIN)
                .header("Origin", ORIGIN_IMG)
                .header("Referer", REFERER_FEE)
                .applyCookie(cookieHeader)
                .post(form)
                .build()
            val json = executeJson(req)
            snapshot = parseBalance(json, snapshot)
            anySuccess = true
        }

        // 3. queryOcsPackageFlowLeftContentRevisedInJune
        runCatching {
            val form = FormBody.Builder()
                .add("duanlianjieabc", "")
                .add("channelCode", "")
                .add("serviceType", "")
                .add("saleChannel", "")
                .add("externalSources", "")
                .add("contactCode", "")
                .add("ticket", "")
                .add("ticketPhone", "")
                .add("ticketChannel", "")
                .add("mobile1", "")
                .add("language", "chinese")
                .build()
            val req = Request.Builder()
                .url("https://mxx.client.10010.com/servicequerybusiness/operationservice/queryOcsPackageFlowLeftContentRevisedInJune")
                .header("User-Agent", UA_FLOW)
                .header("Origin", ORIGIN_IMG)
                .header("Referer", REFERER_FLOW)
                .applyCookie(cookieHeader)
                .post(form)
                .build()
            val json = executeJson(req)
            snapshot = parseFlowDetail(json, snapshot)
            anySuccess = true
        }

        // 4. myInformationForMine
        runCatching {
            val req = Request.Builder()
                .url("$BASE_M/servicequerybusiness/query/myInformationForMine")
                .header("User-Agent", UA_MAIN)
                .header("token_online", token)
                .header("desmobile", desmobile)
                .applyCookie(cookieHeader)
                .post(FormBody.Builder().build())
                .build()
            val json = executeJson(req)
            val data = json.optJSONObject("data")
            val vipPack = data?.optJSONObject("exclusiveService")?.optString("packType").orEmpty()
            if (vipPack.isNotBlank() && snapshot.planName.isBlank()) {
                snapshot = snapshot.copy(planName = vipPack)
            }
        }

        if (!keepAliveOk && !userInfoOk) {
            return CarrierRefreshResult.AuthExpired(context.getString(R.string.carrier_error_unicom_session_expired))
        }
        if (!anySuccess) {
            return CarrierRefreshResult.Failure(
                CarrierError.NETWORK,
                context.getString(R.string.carrier_error_unicom_no_response),
            )
        }

        val updatedAccount = if (token != account.tokenOnline || desmobile != account.desmobile || deviceId != account.deviceId) {
            account.copy(tokenOnline = token, desmobile = desmobile, deviceId = deviceId)
        } else {
            null
        }
        return CarrierRefreshResult.Success(
            snapshot = snapshot.copy(updatedAtMs = System.currentTimeMillis()),
            updatedAccount = updatedAccount,
        )
    }

    private fun parseUserInfoSeven(json: JSONObject, current: CarrierUsageSnapshot): CarrierUsageSnapshot {
        val data = json.optJSONObject("data") ?: return current
        val dataList = data.optJSONArray("dataList")
        var bal = current.balanceYuan
        var flowRemain = current.flowRemainGb
        var voiceRemain = current.voiceRemainMin
        if (dataList != null) {
            for (i in 0 until dataList.length()) {
                val item = dataList.optJSONObject(i) ?: continue
                val type = item.optString("type")
                val number = item.optString("number").toDoubleOrNull() ?: continue
                val unit = item.optString("unit")
                when (type) {
                    "fee" -> bal = number
                    "flow" -> flowRemain = toGb(number, unit)
                    "voice" -> voiceRemain = number.toInt()
                }
            }
        }
        return current.copy(
            balanceYuan = bal,
            flowRemainGb = flowRemain,
            voiceRemainMin = voiceRemain,
        )
    }

    private fun parseBalance(json: JSONObject, current: CarrierUsageSnapshot): CarrierUsageSnapshot {
        val owe = listOf("overBalance", "realowefee", "owefee")
            .firstNotNullOfOrNull { json.optString(it).takeIf { s -> s.isNotBlank() && s != "--" }?.toDoubleOrNull() }
        val bal = json.optString("curntbalancecust")
            .takeIf { it.isNotBlank() && it != "--" }
            ?.toDoubleOrNull()
        val monthFee = listOf("realfeecust", "totalrealfee")
            .firstNotNullOfOrNull { json.optString(it).takeIf { s -> s.isNotBlank() && s != "--" }?.toDoubleOrNull() }
        val finalBal = when {
            bal != null -> bal
            owe != null && owe > 0 -> -owe
            else -> current.balanceYuan
        }
        return current.copy(
            balanceYuan = finalBal,
            monthFeeYuan = monthFee ?: current.monthFeeYuan,
            oweYuan = owe ?: current.oweYuan,
        )
    }

    private fun parseFlowDetail(json: JSONObject, current: CarrierUsageSnapshot): CarrierUsageSnapshot {
        val planName = json.optString("packageName").takeIf { it.isNotBlank() } ?: current.planName
        val flowUnit = json.optString("canuseFlowAllUnit", "GB")
        val canUseFlow = json.optString("canUseFlowAll").toDoubleOrNull()?.let { toGb(it, flowUnit) }
        val usedFlow = json.optString("allUserFlow").toDoubleOrNull()?.let { toGb(it, "MB") }
        val totalFlow = if (canUseFlow != null && usedFlow != null) canUseFlow + usedFlow else current.flowTotalGb

        val voiceUsed = json.optString("voiceHeadUsed").toDoubleOrNull()?.toInt()
        val voiceRemain = json.optString("canUseValueAll").toDoubleOrNull()?.toInt()
        val voiceTotal = json.optString("voiceSumresource").toDoubleOrNull()?.toInt()
            ?: if (voiceUsed != null && voiceRemain != null) voiceUsed + voiceRemain else current.voiceTotalMin

        val smsUsed = json.optString("smsHeadUsed").toDoubleOrNull()?.toInt()
        val smsRemain = json.optString("canUseSmsAll").toDoubleOrNull()?.toInt()
        val smsTotal = json.optString("smsSumresource").toDoubleOrNull()?.toInt()
            ?: if (smsUsed != null && smsRemain != null) smsUsed + smsRemain else current.smsTotal

        return current.copy(
            planName = planName,
            flowRemainGb = canUseFlow ?: current.flowRemainGb,
            flowUsedGb = usedFlow ?: current.flowUsedGb,
            flowTotalGb = totalFlow,
            commonRemainGb = canUseFlow ?: current.commonRemainGb,
            commonUsedGb = usedFlow ?: current.commonUsedGb,
            commonTotalGb = totalFlow ?: current.commonTotalGb,
            voiceUsedMin = voiceUsed ?: current.voiceUsedMin,
            voiceRemainMin = voiceRemain ?: current.voiceRemainMin,
            voiceTotalMin = voiceTotal,
            smsUsed = smsUsed ?: current.smsUsed,
            smsRemain = smsRemain ?: current.smsRemain,
            smsTotal = smsTotal,
        )
    }

    private fun toGb(value: Double, unit: String): Double = when (unit.uppercase()) {
        "TB" -> value * 1024.0
        "MB" -> value / 1024.0
        "KB" -> value / (1024.0 * 1024.0)
        else -> value
    }

    private fun FormBody.Builder.addDeviceFields(deviceId: String): FormBody.Builder = apply {
        add("version", VERSION)
        add("currentVersion", VERSION)
        add("deviceId", deviceId)
        add("deviceCode", deviceId)
        add("deviceModel", "iPhone14,3")
        add("deviceOS", "ios16.0")
        add("netWay", "Wifi")
        add("deviceBrand", "iPhone")
        add("pip", "127.0.0.1")
        add("reqtime", System.currentTimeMillis().toString())
    }

    private fun Request.Builder.applyCookie(cookie: String): Request.Builder = apply {
        if (cookie.isNotBlank()) header("Cookie", cookie)
    }

    private fun executeJsonWithRetry(request: Request): JSONObject {
        return try {
            executeJson(request)
        } catch (_: IOException) {
            executeJson(request)
        }
    }

    private fun executeJson(request: Request): JSONObject {
        client.newCall(request).execute().use { resp ->
            val text = resp.body.string()
            return JSONObject(text)
        }
    }
}
