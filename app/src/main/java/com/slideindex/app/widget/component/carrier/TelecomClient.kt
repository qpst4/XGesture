package com.slideindex.app.widget.component.carrier

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.slideindex.app.R
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.spec.X509EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

/** 电信短信登录会话状态（基于 `Shaobor/Shaobo-Pocket-Carrier/api/telecom.py`）。 */
data class TelecomSmsSession(
    val phone: String,
    val uid: String,
    val key: String = "",
    val isChinatelecom: String = "0",
    val signSignatureString: String = "",
)

/** 电信官方滑块验证图片与校验参数。 */
data class TelecomSliderChallenge(
    val bgBitmap: Bitmap,
    val pieceBitmap: Bitmap,
    val key: String,
    val extraKeyB64: String,
)

/**
 * 中国电信协议客户端：
 * - **主链路（短信验证码，零 deviceUid 成本）**：基于 `Shaobor/Shaobo-Pocket-Carrier/api/telecom.py`
 *   - `POST https://appgologinsz.189.cn/login/client/getLoginRandomCode`
 *   - `POST https://appgologinsz.189.cn/login/client/getSliderVerificationPicture`
 *   - `POST https://appgologinsz.189.cn/login/client/verificationSliderPicture`
 *   - `POST https://appgologinsz.189.cn/login/client/userLoginNormal` (`loginType="2"`)
 *   - 查询：`POST https://appfuwuhd.189.cn:443/query/qryImportantData`
 * - **兼容链路（服务密码）**：基于 `Cp0204/ChinaTelecomMonitor/telecom_class.py`
 */
object TelecomClient {
    private const val TAG = "CarrierTelecom"

    // 服务密码旧通道（Cp0204）
    private const val LEGACY_CLIENT_TYPE = "#12.2.0#channel50#iPhone 14 Pro#"
    private const val LEGACY_UA = "P216010901"
    private const val LEGACY_SHOP_ID = "20002"
    private const val LEGACY_SOURCE = "110003"
    private const val LEGACY_SOURCE_PASSWORD = "Sid98s"

    // 短信登录新通道（Shaobo-Pocket-Carrier）
    private const val SMS_LOGIN_HOST = "https://appgologinsz.189.cn"
    private const val SMS_SERVICE_HOST = "https://appfuwuhd.189.cn:443"
    private const val SMS_DEVICE_MODEL = "iPhone 11 Pro Max"
    private const val SMS_CLIENT_TYPE = "#13.4.0#channel50#$SMS_DEVICE_MODEL#"
    private const val SMS_UA = "P216011001"
    private const val SMS_SHOP_ID = "20004"
    private const val SMS_SOURCE = "120002"
    private const val SMS_SOURCE_PASSWORD = "TiqmIZ"

    private const val PUB_KEY_B64 =
        "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDBkLT15ThVgz6/NOl6s8GNPofd" +
            "WzWbCkWnkaAm7O2LjkM1H7dMvzkiqdxU02jamGRHLX/ZNMCXHnPcW/sDhiFCBN18" +
            "qFvy8g6VYb9QtroI09e176s+ZCtiv7hbin2cCTj99iUpnEloZm19lwHyo69u5UMi" +
            "PMpq0/XKBO8lYhN/gwIDAQAB"

    private val JSON_MEDIA_TYPE = "application/json; charset=UTF-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun transNumber(raw: String, encode: Boolean = true): String {
        val delta = if (encode) 2 else -2
        return buildString(raw.length) {
            for (ch in raw) {
                append(((ch.code + delta) and 0xFFFF).toChar())
            }
        }
    }

    private fun md5Hex(raw: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(raw.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun rsaEncrypt(plain: String): String {
        val keyBytes = Base64.decode(PUB_KEY_B64, Base64.DEFAULT)
        val pubKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(keyBytes))
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, pubKey)
        return Base64.encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    private fun aesEcbEncryptB64(plain: String, keyBytes: ByteArray): String {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"))
        return Base64.encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    private fun nowTs(pattern: String): String =
        SimpleDateFormat(pattern, Locale.US).format(Date())

    private fun smsLoginPost(
        code: String,
        params: JSONObject,
        headerExtra: Map<String, String> = emptyMap(),
    ): JSONObject {
        val hdr = JSONObject().apply {
            put("broadAccount", "")
            put("broadToken", "")
            put("fixedLineAccount", "")
            put("fixedLineToken", "")
            put("provinceCode", "")
            put("code", code)
            put("source", SMS_SOURCE)
            put("sourcePassword", SMS_SOURCE_PASSWORD)
            put("userLoginName", "")
            put("clientType", SMS_CLIENT_TYPE)
            put("token", "")
            put("timestamp", nowTs("yyyyMMddHHmmss"))
            put("shopId", SMS_SHOP_ID)
            headerExtra.forEach { (k, v) -> put(k, v) }
        }
        val body = JSONObject().apply {
            put("headerInfos", hdr)
            put("content", JSONObject().apply {
                put("attach", "iPhone")
                put("fieldData", params)
            })
        }
        val resp = postJson("$SMS_LOGIN_HOST/login/client/$code", body, SMS_UA)
        return resp.optJSONObject("responseData") ?: JSONObject()
    }

    /** 第 1 步：初始化短信会话并拉取官方滑块图片。 */
    fun prepareSliderChallenge(context: Context, phone: String): Result<Pair<TelecomSmsSession, TelecomSliderChallenge>> {
        val cleanPhone = phone.trim()
        if (cleanPhone.length != 11) {
            return Result.failure(
                IllegalArgumentException(context.getString(R.string.carrier_error_telecom_phone_invalid)),
            )
        }
        return runCatching {
            val uid = md5Hex("CT_IOS_11_$cleanPhone")
            val p1 = JSONObject().apply {
                put("deviceUid", uid)
                put("imsi", "")
                put("key", "")
                put("payType", "")
                put("phoneNum", transNumber(cleanPhone))
                put("salesProdId", "")
                put("scene", "55")
                put("signSignatureString", "")
                put("validationCode", "")
            }
            val rd1 = smsLoginPost("getLoginRandomCode", p1)
            val d1 = rd1.optJSONObject("data")
            val key1 = d1?.optString("key").orEmpty()
            val isct = d1?.optString("isChinatelecom").orEmpty().ifBlank { "0" }
            Log.d(TAG, "initRandomCode code=${rd1.optString("resultCode")} hasKey=${key1.isNotBlank()} isct=$isct")

            val p2 = JSONObject().apply {
                put("account", transNumber(cleanPhone))
                put("clientType", "1")
                put("deviceUid", transNumber(uid))
                put("scene", "1")
            }
            val rd2 = smsLoginPost("getSliderVerificationPicture", p2)
            val d2 = rd2.optJSONObject("data")
                ?: throw IllegalStateException(
                    rd2.optString("resultDesc").ifBlank {
                        context.getString(R.string.carrier_error_telecom_slider_image_failed)
                    },
                )
            val bgB64 = d2.optString("backgroundImg").ifBlank { d2.optString("bigImg") }
            val pieceB64 = d2.optString("sliderImg").ifBlank { d2.optString("smallImg") }
            val sliderKey = d2.optString("key")
            val extra = d2.optString("extra")
            if (bgB64.isBlank() || pieceB64.isBlank() || sliderKey.isBlank() || extra.isBlank()) {
                throw IllegalStateException(context.getString(R.string.carrier_error_telecom_slider_params))
            }
            val bgBytes = Base64.decode(bgB64, Base64.DEFAULT)
            val pieceBytes = Base64.decode(pieceB64, Base64.DEFAULT)
            val bgBmp = BitmapFactory.decodeByteArray(bgBytes, 0, bgBytes.size)
                ?: throw IllegalStateException(context.getString(R.string.carrier_error_telecom_slider_bg_decode))
            val pieceBmp = BitmapFactory.decodeByteArray(pieceBytes, 0, pieceBytes.size)
                ?: throw IllegalStateException(context.getString(R.string.carrier_error_telecom_slider_piece_decode))
            val session = TelecomSmsSession(
                phone = cleanPhone,
                uid = uid,
                key = key1,
                isChinatelecom = isct,
            )
            val challenge = TelecomSliderChallenge(
                bgBitmap = bgBmp,
                pieceBitmap = pieceBmp,
                key = sliderKey,
                extraKeyB64 = extra,
            )
            session to challenge
        }
    }

    /** 第 2 步：提交用户手动拖动的滑块结果并下发短信验证码。 */
    fun verifySliderAndSendSms(
        context: Context,
        session: TelecomSmsSession,
        challenge: TelecomSliderChallenge,
        distanceRatio: Float,
        startTimeMs: Long,
        endTimeMs: Long,
    ): Result<TelecomSmsSession> {
        return runCatching {
            val kb = Base64.decode(challenge.extraKeyB64, Base64.DEFAULT)
            val dist = distanceRatio.coerceIn(0f, 1f).toDouble()
            val safeEnd = maxOf(endTimeMs, startTimeMs + 300L)
            val steps = 15
            val stepDuration = maxOf(20L, (safeEnd - startTimeMs) / steps)
            val track = (1..steps).joinToString("%") { i ->
                val frac = (dist * i) / steps
                val ts = startTimeMs + i * stepDuration
                "%.3f#0.000#%d".format(Locale.US, frac, ts)
            }
            val vp = JSONObject().apply {
                put("account", transNumber(session.phone))
                put("clientType", "1")
                put("deviceUid", transNumber(session.uid))
                put("distance", aesEcbEncryptB64("%.4f".format(Locale.US, dist), kb))
                put("endTime", aesEcbEncryptB64(safeEnd.toString(), kb))
                put("startTime", aesEcbEncryptB64(startTimeMs.toString(), kb))
                put("key", challenge.key)
                put("scene", "1")
                put("shopId", SMS_SHOP_ID)
                put("slidingTrack", aesEcbEncryptB64(track, kb))
            }
            val rd = smsLoginPost("verificationSliderPicture", vp)
            val sign = rd.optJSONObject("data")?.optString("signSignatureString").orEmpty()
            Log.d(
                TAG,
                "verifySlider code=${rd.optString("resultCode")} hasSign=${sign.isNotBlank()} desc=${rd.optString("resultDesc")}",
            )
            if (sign.isBlank()) {
                throw IllegalStateException(
                    rd.optString("resultDesc").ifBlank {
                        context.getString(R.string.carrier_error_telecom_slider_verify)
                    },
                )
            }
            val p3 = JSONObject().apply {
                put("deviceUid", session.uid)
                put("imsi", "")
                put("key", session.key)
                put("payType", "")
                put("phoneNum", transNumber(session.phone))
                put("salesProdId", "")
                put("scene", "55")
                put("signSignatureString", sign)
                put("validationCode", "")
            }
            val rd3 = smsLoginPost("getLoginRandomCode", p3)
            val d3 = rd3.optJSONObject("data")
            val code = rd3.optString("resultCode")
            val desc = rd3.optString("resultDesc")
            Log.d(TAG, "sendSms code=$code desc=$desc")
            val ok = code == "0" || code == "0000" ||
                desc.contains("成功") || desc.contains("60s") || desc.contains("重复获取") // i18n-ignore protocol response matcher
            if (!ok) {
                throw IllegalStateException(
                    desc.ifBlank { context.getString(R.string.carrier_error_telecom_sms_send, code) },
                )
            }
            session.copy(
                key = d3?.optString("key")?.takeIf { it.isNotBlank() } ?: session.key,
                isChinatelecom = d3?.optString("isChinatelecom")?.takeIf { it.isNotBlank() } ?: session.isChinatelecom,
                signSignatureString = sign,
            )
        }
    }

    /** 第 3 步：使用短信验证码完成登录并提取 token。 */
    fun loginWithSms(context: Context, session: TelecomSmsSession, smsCode: String): Result<CarrierAccount> {
        val code = smsCode.trim()
        if (code.length < 4) {
            return Result.failure(IllegalArgumentException(context.getString(R.string.carrier_error_sms_code_required)))
        }
        return runCatching {
            val ts = nowTs("yyyyMMddHHmmss")
            val modelPrefix = SMS_DEVICE_MODEL.take(10).padEnd(10, ' ')
            val plain = modelPrefix + "16.1." + session.uid.take(12) +
                session.phone.take(11) + ts.take(14) +
                code.take(6).padEnd(6, '$') +
                "0".padEnd(4, '$') +
                "0.000000".take(2)
            val authB64 = Base64.encodeToString(
                transNumber(code).toByteArray(Charsets.UTF_8),
                Base64.NO_WRAP,
            )
            val fd = JSONObject().apply {
                put("accountType", "")
                put("authentication", authB64)
                put("clientType", "1")
                put("deviceUid", session.uid)
                put("isChinatelecom", session.isChinatelecom.ifBlank { "1" })
                put("loginAuthCipherAsymmertric", rsaEncrypt(plain))
                put("loginType", "2")
                put("phoneNum", transNumber(session.phone))
                put("signSignatureString", "")
                put("systemVersion", "16.1.1")
            }
            val rd = smsLoginPost(
                code = "userLoginNormal",
                params = fd,
                headerExtra = mapOf(
                    "userLoginName" to transNumber(session.phone),
                    "timestamp" to ts,
                ),
            )
            val resultCode = rd.optString("resultCode")
            val resultDesc = rd.optString("resultDesc")
            val loginResult = rd.optJSONObject("data")?.optJSONObject("loginSuccessResult")
            val token = loginResult?.optString("token").orEmpty()
            Log.d(TAG, "loginWithSms code=$resultCode hasToken=${token.isNotBlank()} desc=$resultDesc")
            if (token.isBlank()) {
                throw IllegalStateException(
                    resultDesc.ifBlank {
                        context.getString(R.string.carrier_error_telecom_sms_login, resultCode)
                    },
                )
            }
            CarrierAccount(
                id = "telecom_${session.phone}",
                type = CarrierType.TELECOM,
                label = context.getString(R.string.carrier_type_telecom_short),
                phone = session.phone,
                telecomToken = token,
                provinceCode = loginResult?.optString("provinceCode").orEmpty().ifBlank { "600204" },
                cityCode = loginResult?.optString("cityCode").orEmpty().ifBlank { "8610100" },
                telecomUid = session.uid,
                telecomUseSmsChannel = true,
            )
        }
    }

    /** 兼容模式：服务密码登录（自动传入本机 ANDROID_ID）。 */
    fun login(
        context: Context,
        phone: String,
        password: String,
        androidId: String = "",
    ): Result<CarrierAccount> {
        val cleanPhone = phone.trim()
        val cleanPwd = password.trim()
        if (cleanPhone.length < 11 || cleanPwd.isEmpty()) {
            return Result.failure(
                IllegalArgumentException(context.getString(R.string.carrier_error_telecom_credentials)),
            )
        }
        return runCatching {
            val uuid = Random.nextLong(1_000_000_000_000_000L, 9_999_999_999_999_999L).toString()
            val ts = nowTs("yyyyMMddHHmmss")
            val encStr = "iPhone 14 13.2.${uuid.take(12)}$cleanPhone$ts${cleanPwd}0\$\$\$0."
            val body = JSONObject().apply {
                put("content", JSONObject().apply {
                    put("fieldData", JSONObject().apply {
                        put("accountType", "")
                        put("androidId", androidId)
                        put("authentication", transNumber(cleanPwd))
                        put("deviceUid", "")
                        put("isChinatelecom", "")
                        put("loginAuthCipher", "")
                        put("loginAuthCipherAsymmertric", rsaEncrypt(encStr))
                        put("loginType", "4")
                        put("phoneNum", transNumber(cleanPhone))
                        put("signSignatureString", "")
                        put("systemVersion", "13.2.3")
                    })
                    put("attach", "test")
                })
                put("headerInfos", JSONObject().apply {
                    put("broadAccount", "")
                    put("broadToken", "")
                    put("code", "userLoginNormal")
                    put("clientType", LEGACY_CLIENT_TYPE)
                    put("fixedLineAccount", "")
                    put("fixedLineToken", "")
                    put("provinceCode", "")
                    put("timestamp", ts)
                    put("shopId", LEGACY_SHOP_ID)
                    put("source", LEGACY_SOURCE)
                    put("sourcePassword", LEGACY_SOURCE_PASSWORD)
                    put("token", "")
                    put("userLoginName", transNumber(cleanPhone))
                })
            }
            val resp = postJson("https://appgologin.189.cn:9031/login/client/userLoginNormal", body, LEGACY_UA)
            val responseData = resp.optJSONObject("responseData")
            val resultCode = responseData?.optString("resultCode").orEmpty()
            val resultDesc = responseData?.optString("resultDesc").orEmpty()
            val dataObj = responseData?.optJSONObject("data")
            val loginResult = dataObj?.optJSONObject("loginSuccessResult") ?: dataObj
            val token = loginResult?.optString("token").orEmpty()
                .ifBlank { dataObj?.optString("token").orEmpty() }
            Log.d(TAG, "legacyLogin resultCode=$resultCode hasToken=${token.isNotBlank()} desc=$resultDesc")
            if (token.isBlank()) {
                val msg = when {
                    resultCode == "3006" -> context.getString(R.string.carrier_error_telecom_risk)
                    resultDesc.isNotBlank() -> resultDesc
                    else -> context.getString(R.string.carrier_error_telecom_login_code, resultCode)
                }
                throw IllegalStateException(msg)
            }
            CarrierAccount(
                id = "telecom_$cleanPhone",
                type = CarrierType.TELECOM,
                label = context.getString(R.string.carrier_type_telecom_short),
                phone = cleanPhone,
                servicePassword = cleanPwd,
                telecomToken = token,
                provinceCode = loginResult?.optString("provinceCode").orEmpty().ifBlank { "600101" },
                cityCode = loginResult?.optString("cityCode").orEmpty().ifBlank { "8441900" },
                telecomUseSmsChannel = false,
            )
        }
    }

    fun fetch(context: Context, account: CarrierAccount): CarrierRefreshResult {
        var currentAccount = account
        var token = account.telecomToken
        if (token.isBlank()) {
            if (account.servicePassword.isBlank()) {
                return CarrierRefreshResult.AuthExpired(
                    context.getString(R.string.carrier_error_telecom_missing_login),
                )
            }
            val fresh = login(context, account.phone, account.servicePassword).getOrElse {
                return CarrierRefreshResult.AuthExpired(
                    it.message ?: context.getString(R.string.carrier_error_telecom_login_failed),
                )
            }
            currentAccount = fresh.copy(id = account.id, label = account.label)
            token = fresh.telecomToken
        }

        val firstTry = queryImportantData(context, currentAccount, token)
        if (firstTry is CarrierRefreshResult.Success) {
            return if (currentAccount != account) firstTry.copy(updatedAccount = currentAccount) else firstTry
        }
        if (firstTry is CarrierRefreshResult.AuthExpired && account.servicePassword.isNotBlank()) {
            val fresh = login(context, account.phone, account.servicePassword).getOrElse {
                return CarrierRefreshResult.AuthExpired(
                    context.getString(R.string.carrier_error_telecom_session_expired),
                )
            }
            val merged = fresh.copy(id = account.id, label = account.label)
            val retry = queryImportantData(context, merged, merged.telecomToken)
            return if (retry is CarrierRefreshResult.Success) retry.copy(updatedAccount = merged) else retry
        }
        return firstTry
    }

    private fun queryImportantData(context: Context, account: CarrierAccount, token: String): CarrierRefreshResult {
        return runCatching {
            val useSms = account.telecomUseSmsChannel
            val url = if (useSms) {
                "$SMS_SERVICE_HOST/query/qryImportantData"
            } else {
                "https://appfuwu.189.cn:9021/query/qryImportantData"
            }
            val ts = if (useSms) nowTs("yyyyMMddHHmmss") else nowTs("yyyyMMddHHmm00")
            val body = JSONObject().apply {
                put("content", JSONObject().apply {
                    put("fieldData", JSONObject().apply {
                        put("provinceCode", account.provinceCode.ifBlank { "600204" })
                        put("cityCode", account.cityCode.ifBlank { "8610100" })
                        put("shopId", if (useSms) SMS_SHOP_ID else LEGACY_SHOP_ID)
                        put("isChinatelecom", "0")
                        put("account", transNumber(account.phone))
                    })
                    put("attach", if (useSms) "iPhone" else "test")
                })
                put("headerInfos", JSONObject().apply {
                    put("code", if (useSms) "qryImportantData" else "userFluxPackage")
                    put("clientType", if (useSms) SMS_CLIENT_TYPE else LEGACY_CLIENT_TYPE)
                    put("timestamp", ts)
                    put("shopId", if (useSms) SMS_SHOP_ID else LEGACY_SHOP_ID)
                    put("source", if (useSms) SMS_SOURCE else LEGACY_SOURCE)
                    put("sourcePassword", if (useSms) SMS_SOURCE_PASSWORD else LEGACY_SOURCE_PASSWORD)
                    put("provinceCode", account.provinceCode)
                    put("userLoginName", transNumber(account.phone))
                    put("token", token)
                })
            }
            val resp = postJson(url, body, if (useSms) SMS_UA else LEGACY_UA)
            val resultCode = resp.optJSONObject("responseData")?.optString("resultCode").orEmpty()
            val headerCode = resp.optJSONObject("headerInfos")?.optString("code").orEmpty()
            val data = resp.optJSONObject("responseData")?.optJSONObject("data")
            Log.d(
                TAG,
                "qryImportantData sms=$useSms headerCode=$headerCode resultCode=$resultCode hasData=${data != null}",
            )
            if (data == null) {
                val msg = resp.optJSONObject("responseData")?.optString("resultDesc").orEmpty()
                return if (headerCode in listOf("1001", "2001", "9999", "X201", "X110") ||
                    resultCode.contains("9999") || msg.contains("登录") || msg.contains("失效") // i18n-ignore protocol response matcher
                ) {
                    CarrierRefreshResult.AuthExpired(
                        msg.ifBlank { context.getString(R.string.carrier_error_telecom_expired) },
                    )
                } else {
                    CarrierRefreshResult.Failure(
                        CarrierError.PARSE,
                        msg.ifBlank { context.getString(R.string.carrier_error_telecom_empty) },
                    )
                }
            }
            CarrierRefreshResult.Success(parseSummary(data, account.phone))
        }.getOrElse {
            CarrierRefreshResult.Failure(
                CarrierError.NETWORK,
                it.message ?: context.getString(R.string.carrier_error_telecom_query_failed),
            )
        }
    }

    private fun parseSummary(data: JSONObject, phone: String): CarrierUsageSnapshot {
        val flowInfo = data.optJSONObject("flowInfo")
        val totalAmount = flowInfo?.optJSONObject("totalAmount")
        val flowUsedKb = totalAmount?.optDouble("used", 0.0) ?: 0.0
        val flowRemainKb = totalAmount?.optDouble("balance", 0.0) ?: 0.0
        val flowTotalKb = flowUsedKb + flowRemainKb

        val commonFlow = flowInfo?.optJSONObject("commonFlow")
        val commonUsedKb = commonFlow?.optDouble("used", 0.0) ?: 0.0
        val commonRemainKb = commonFlow?.optDouble("balance", 0.0) ?: 0.0
        val commonTotalKb = commonUsedKb + commonRemainKb

        val specialAmount = flowInfo?.optJSONObject("specialAmount")
        val specialUsedKb = specialAmount?.optDouble("used", 0.0) ?: 0.0
        val specialRemainKb = specialAmount?.optDouble("balance", 0.0) ?: 0.0
        val specialTotalKb = specialUsedKb + specialRemainKb

        val voiceData = data.optJSONObject("voiceInfo")?.optJSONObject("voiceDataInfo")
        val voiceUsed = voiceData?.optInt("used", 0) ?: 0
        val voiceRemain = voiceData?.optInt("balance", 0) ?: 0
        val voiceTotal = voiceData?.optInt("total", voiceUsed + voiceRemain) ?: (voiceUsed + voiceRemain)

        val balanceYuan = data.optJSONObject("balanceInfo")
            ?.optJSONObject("indexBalanceDataInfo")
            ?.optString("balance")
            ?.toDoubleOrNull()

        val monthFee = data.optJSONObject("balanceInfo")
            ?.optJSONObject("indexBalanceDataInfo")
            ?.optString("realTimeFee")
            ?.toDoubleOrNull()

        val planName = data.optJSONObject("userInfo")?.optString("packageName")
            ?.ifBlank { data.optString("packageName") }
            .orEmpty()

        val packages = ArrayList<CarrierFlowPackage>()
        val flowList = flowInfo?.optJSONArray("flowList")
        if (flowList != null) {
            for (i in 0 until flowList.length()) {
                val item = flowList.optJSONObject(i) ?: continue
                val title = item.optString("title")
                if (!title.contains("流量")) continue // i18n-ignore protocol response matcher
                val usedGb = parseFlowGb(item.optString("leftTitleHh"))
                val remainGb = parseFlowGb(item.optString("rightTitleHh"))
                if (usedGb > 0.0 || remainGb > 0.0) {
                    packages.add(
                        CarrierFlowPackage(
                            name = title,
                            usedGb = usedGb,
                            remainGb = remainGb,
                            totalGb = usedGb + remainGb,
                        ),
                    )
                }
            }
        }

        val kbToGb = 1024.0 * 1024.0
        return CarrierUsageSnapshot(
            carrierType = CarrierType.TELECOM,
            phone = phone,
            planName = planName,
            balanceYuan = balanceYuan,
            monthFeeYuan = monthFee,
            flowTotalGb = flowTotalKb / kbToGb,
            flowUsedGb = flowUsedKb / kbToGb,
            flowRemainGb = flowRemainKb / kbToGb,
            commonTotalGb = commonTotalKb / kbToGb,
            commonUsedGb = commonUsedKb / kbToGb,
            commonRemainGb = commonRemainKb / kbToGb,
            specialTotalGb = specialTotalKb / kbToGb,
            specialUsedGb = specialUsedKb / kbToGb,
            specialRemainGb = specialRemainKb / kbToGb,
            voiceTotalMin = voiceTotal,
            voiceUsedMin = voiceUsed,
            voiceRemainMin = voiceRemain,
            packages = packages,
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    private fun parseFlowGb(raw: String): Double {
        val m = Regex("([\\d.]+)\\s*(TB|GB|MB|KB)", RegexOption.IGNORE_CASE).find(raw) ?: return 0.0
        val value = m.groupValues[1].toDoubleOrNull() ?: return 0.0
        return when (m.groupValues[2].uppercase(Locale.US)) {
            "TB" -> value * 1024.0
            "MB" -> value / 1024.0
            "KB" -> value / (1024.0 * 1024.0)
            else -> value
        }
    }

    private fun postJson(url: String, body: JSONObject, ua: String): JSONObject {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("Content-Type", "application/json; charset=UTF-8")
            .header("user-agent", ua)
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body.string()
            Log.d(TAG, "POST ${url.substringAfterLast('/')} status=${resp.code} len=${raw.length}")
            return JSONObject(raw)
        }
    }
}
