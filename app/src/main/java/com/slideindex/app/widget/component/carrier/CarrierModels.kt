package com.slideindex.app.widget.component.carrier

import androidx.annotation.StringRes
import com.slideindex.app.R
import org.json.JSONArray
import org.json.JSONObject

enum class CarrierType(val id: String) {
    UNICOM("unicom"),
    TELECOM("telecom"),
    MOBILE("mobile"),
    ;

    companion object {
        fun fromId(id: String?): CarrierType = entries.firstOrNull { it.id == id } ?: UNICOM
    }
}

@StringRes
fun CarrierType.displayNameRes(): Int = when (this) {
    CarrierType.UNICOM -> R.string.carrier_type_unicom
    CarrierType.TELECOM -> R.string.carrier_type_telecom
    CarrierType.MOBILE -> R.string.carrier_type_mobile
}

@StringRes
fun CarrierType.shortNameRes(): Int = when (this) {
    CarrierType.UNICOM -> R.string.carrier_type_unicom_short
    CarrierType.TELECOM -> R.string.carrier_type_telecom_short
    CarrierType.MOBILE -> R.string.carrier_type_mobile_short
}

enum class CarrierError {
    NOT_BOUND,
    AUTH_FAILED,
    SERVER_BUSY,
    NETWORK,
    PARSE,
}

data class CarrierAccount(
    val id: String,
    val type: CarrierType,
    val label: String,
    val phone: String = "",
    // Unicom
    val tokenOnline: String = "",
    val desmobile: String = "",
    val deviceId: String = "",
    val appCookies: Map<String, String> = emptyMap(),
    // Telecom
    val servicePassword: String = "",
    val telecomToken: String = "",
    val provinceCode: String = "",
    val cityCode: String = "",
    val telecomUid: String = "",
    val telecomUseSmsChannel: Boolean = false,
    // Mobile
    val mobileCookies: String = "",
    val mobileMarginUrl: String = "",
    val mobileMarginBody: String = "",
    val mobileBalanceUrl: String = "",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("type", type.id)
        put("label", label)
        put("phone", phone)
        put("tokenOnline", tokenOnline)
        put("desmobile", desmobile)
        put("deviceId", deviceId)
        put("appCookies", JSONObject().apply {
            appCookies.forEach { (k, v) -> put(k, v) }
        })
        put("servicePassword", servicePassword)
        put("telecomToken", telecomToken)
        put("provinceCode", provinceCode)
        put("cityCode", cityCode)
        put("telecomUid", telecomUid)
        put("telecomUseSmsChannel", telecomUseSmsChannel)
        put("mobileCookies", mobileCookies)
        put("mobileMarginUrl", mobileMarginUrl)
        put("mobileMarginBody", mobileMarginBody)
        put("mobileBalanceUrl", mobileBalanceUrl)
    }

    companion object {
        fun fromJson(obj: JSONObject): CarrierAccount {
            val cookieObj = obj.optJSONObject("appCookies")
            val cookies = LinkedHashMap<String, String>()
            if (cookieObj != null) {
                val keys = cookieObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    cookies[k] = cookieObj.optString(k, "")
                }
            }
            return CarrierAccount(
                id = obj.optString("id", System.currentTimeMillis().toString()),
                type = CarrierType.fromId(obj.optString("type", "unicom")),
                label = obj.optString("label", "卡1"), // i18n-ignore legacy stored data default
                phone = obj.optString("phone", ""),
                tokenOnline = obj.optString("tokenOnline", ""),
                desmobile = obj.optString("desmobile", ""),
                deviceId = obj.optString("deviceId", ""),
                appCookies = cookies,
                servicePassword = obj.optString("servicePassword", ""),
                telecomToken = obj.optString("telecomToken", ""),
                provinceCode = obj.optString("provinceCode", ""),
                cityCode = obj.optString("cityCode", ""),
                telecomUid = obj.optString("telecomUid", ""),
                telecomUseSmsChannel = obj.optBoolean("telecomUseSmsChannel", false),
                mobileCookies = obj.optString("mobileCookies", ""),
                mobileMarginUrl = obj.optString("mobileMarginUrl", ""),
                mobileMarginBody = obj.optString("mobileMarginBody", ""),
                mobileBalanceUrl = obj.optString("mobileBalanceUrl", ""),
            )
        }
    }
}

data class CarrierFlowPackage(
    val name: String,
    val usedGb: Double = 0.0,
    val totalGb: Double = 0.0,
    val remainGb: Double = 0.0,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("usedGb", usedGb)
        put("totalGb", totalGb)
        put("remainGb", remainGb)
    }

    companion object {
        fun fromJson(obj: JSONObject): CarrierFlowPackage = CarrierFlowPackage(
            name = obj.optString("name", ""),
            usedGb = obj.optDouble("usedGb", 0.0),
            totalGb = obj.optDouble("totalGb", 0.0),
            remainGb = obj.optDouble("remainGb", 0.0),
        )
    }
}

data class CarrierUsageSnapshot(
    val carrierType: CarrierType = CarrierType.UNICOM,
    val phone: String = "",
    val planName: String = "",
    // Balance & fees (yuan)
    val balanceYuan: Double? = null,
    val monthFeeYuan: Double? = null,
    val oweYuan: Double? = null,
    // Total flow (GB)
    val flowTotalGb: Double? = null,
    val flowUsedGb: Double? = null,
    val flowRemainGb: Double? = null,
    // Common flow (GB)
    val commonTotalGb: Double? = null,
    val commonUsedGb: Double? = null,
    val commonRemainGb: Double? = null,
    // Special / directed flow (GB)
    val specialTotalGb: Double? = null,
    val specialUsedGb: Double? = null,
    val specialRemainGb: Double? = null,
    // Voice (minutes)
    val voiceTotalMin: Int? = null,
    val voiceUsedMin: Int? = null,
    val voiceRemainMin: Int? = null,
    // SMS (count)
    val smsTotal: Int? = null,
    val smsUsed: Int? = null,
    val smsRemain: Int? = null,
    val packages: List<CarrierFlowPackage> = emptyList(),
    val updatedAtMs: Long = 0L,
) {
    fun effectiveFlowRemainGb(): Double? = flowRemainGb
        ?: if (flowTotalGb != null && flowUsedGb != null) (flowTotalGb - flowUsedGb).coerceAtLeast(0.0) else null

    fun effectiveFlowFraction(): Float {
        val total = flowTotalGb ?: return 0f
        if (total <= 0.0) return 0f
        val remain = effectiveFlowRemainGb() ?: return 0f
        return (remain / total).toFloat().coerceIn(0f, 1f)
    }

    fun effectiveCommonFraction(): Float {
        val total = commonTotalGb ?: return 0f
        if (total <= 0.0) return 0f
        val remain = commonRemainGb ?: (commonUsedGb?.let { (total - it).coerceAtLeast(0.0) }) ?: return 0f
        return (remain / total).toFloat().coerceIn(0f, 1f)
    }

    fun effectiveSpecialFraction(): Float {
        val total = specialTotalGb ?: return 0f
        if (total <= 0.0) return 0f
        val remain = specialRemainGb ?: (specialUsedGb?.let { (total - it).coerceAtLeast(0.0) }) ?: return 0f
        return (remain / total).toFloat().coerceIn(0f, 1f)
    }

    fun effectiveVoiceRemainMin(): Int? = voiceRemainMin
        ?: if (voiceTotalMin != null && voiceUsedMin != null) (voiceTotalMin - voiceUsedMin).coerceAtLeast(0) else null

    fun effectiveVoiceFraction(): Float {
        val total = voiceTotalMin ?: return 0f
        if (total <= 0) return 0f
        val remain = effectiveVoiceRemainMin() ?: return 0f
        return (remain.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }

    fun effectiveFeeFraction(): Float {
        val bal = balanceYuan ?: return 0f
        if (bal <= 0.0) return 0f
        val month = (monthFeeYuan ?: 0.0).coerceAtLeast(0.0)
        val denom = bal + month
        if (denom <= 0.0) return 0.5f
        return (bal / denom).toFloat().coerceIn(0.05f, 1f)
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("carrierType", carrierType.id)
        put("phone", phone)
        put("planName", planName)
        balanceYuan?.let { put("balanceYuan", it) }
        monthFeeYuan?.let { put("monthFeeYuan", it) }
        oweYuan?.let { put("oweYuan", it) }
        flowTotalGb?.let { put("flowTotalGb", it) }
        flowUsedGb?.let { put("flowUsedGb", it) }
        flowRemainGb?.let { put("flowRemainGb", it) }
        commonTotalGb?.let { put("commonTotalGb", it) }
        commonUsedGb?.let { put("commonUsedGb", it) }
        commonRemainGb?.let { put("commonRemainGb", it) }
        specialTotalGb?.let { put("specialTotalGb", it) }
        specialUsedGb?.let { put("specialUsedGb", it) }
        specialRemainGb?.let { put("specialRemainGb", it) }
        voiceTotalMin?.let { put("voiceTotalMin", it) }
        voiceUsedMin?.let { put("voiceUsedMin", it) }
        voiceRemainMin?.let { put("voiceRemainMin", it) }
        smsTotal?.let { put("smsTotal", it) }
        smsUsed?.let { put("smsUsed", it) }
        smsRemain?.let { put("smsRemain", it) }
        put("packages", JSONArray().apply {
            packages.forEach { put(it.toJson()) }
        })
        put("updatedAtMs", updatedAtMs)
    }

    companion object {
        private fun JSONObject.optNullableDouble(key: String): Double? =
            if (has(key) && !isNull(key)) optDouble(key).takeIf { !it.isNaN() } else null

        private fun JSONObject.optNullableInt(key: String): Int? =
            if (has(key) && !isNull(key)) optInt(key) else null

        fun fromJson(obj: JSONObject): CarrierUsageSnapshot {
            val pkgs = ArrayList<CarrierFlowPackage>()
            val arr = obj.optJSONArray("packages")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { pkgs.add(CarrierFlowPackage.fromJson(it)) }
                }
            }
            return CarrierUsageSnapshot(
                carrierType = CarrierType.fromId(obj.optString("carrierType", "unicom")),
                phone = obj.optString("phone", ""),
                planName = obj.optString("planName", ""),
                balanceYuan = obj.optNullableDouble("balanceYuan"),
                monthFeeYuan = obj.optNullableDouble("monthFeeYuan"),
                oweYuan = obj.optNullableDouble("oweYuan"),
                flowTotalGb = obj.optNullableDouble("flowTotalGb"),
                flowUsedGb = obj.optNullableDouble("flowUsedGb"),
                flowRemainGb = obj.optNullableDouble("flowRemainGb"),
                commonTotalGb = obj.optNullableDouble("commonTotalGb"),
                commonUsedGb = obj.optNullableDouble("commonUsedGb"),
                commonRemainGb = obj.optNullableDouble("commonRemainGb"),
                specialTotalGb = obj.optNullableDouble("specialTotalGb"),
                specialUsedGb = obj.optNullableDouble("specialUsedGb"),
                specialRemainGb = obj.optNullableDouble("specialRemainGb"),
                voiceTotalMin = obj.optNullableInt("voiceTotalMin"),
                voiceUsedMin = obj.optNullableInt("voiceUsedMin"),
                voiceRemainMin = obj.optNullableInt("voiceRemainMin"),
                smsTotal = obj.optNullableInt("smsTotal"),
                smsUsed = obj.optNullableInt("smsUsed"),
                smsRemain = obj.optNullableInt("smsRemain"),
                packages = pkgs,
                updatedAtMs = obj.optLong("updatedAtMs", 0L),
            )
        }
    }
}

sealed interface CarrierRefreshResult {
    data class Success(val snapshot: CarrierUsageSnapshot, val updatedAccount: CarrierAccount? = null) : CarrierRefreshResult
    data class CachedFallback(val snapshot: CarrierUsageSnapshot, val error: CarrierError, val message: String) : CarrierRefreshResult
    data class AuthExpired(val message: String) : CarrierRefreshResult
    data class Failure(val error: CarrierError, val message: String) : CarrierRefreshResult
}

fun maskPhoneNumber(phone: String): String {
    val clean = phone.trim()
    if (clean.length < 7) return clean
    if (clean.length == 11) {
        return "${clean.substring(0, 3)}****${clean.substring(7)}"
    }
    return "${clean.take(2)}***${clean.takeLast(2)}"
}
