package com.slideindex.app.appcontrol

import android.content.Context
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal data class AppBatteryHistoryEntry(
    val packageName: String,
    val label: String,
    val drainMah: Float,
    val drainPct: Float,
)

internal data class AppBatteryHistorySnapshot(
    val lastCharge: List<AppBatteryHistoryEntry> = emptyList(),
    val today: List<AppBatteryHistoryEntry> = emptyList(),
    val week: List<AppBatteryHistoryEntry> = emptyList(),
)

/**
 * 原版 HUD「Battery & System Vitals」的耗电历史简化移植：按 delta 累计每日应用 mAh，
 * 保留 LAST CHARGE / TODAY / 7D 三个窗口。每次扫描后写入本机 prefs，不清空其它数据。
 */
internal object AppBatteryHistoryStore {
    private const val PREFS = "app_control_battery_history"
    private const val KEY_JSON = "state"
    private const val MAX_DAYS = 7

    private data class State(
        var lastRawPkgMah: MutableMap<String, Float> = linkedMapOf(),
        var lastRawTotalMah: Float = 0f,
        var daily: MutableMap<String, MutableMap<String, Float>> = linkedMapOf(),
        var lastCharge: MutableMap<String, Float> = linkedMapOf(),
    )

    fun ingest(
        context: Context,
        battery: List<BatteryAppUse>,
        labels: Map<String, String>,
        nowMs: Long = System.currentTimeMillis(),
    ): AppBatteryHistorySnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val state = readState(prefs.getString(KEY_JSON, null))
        val current = battery.associate { it.packageName to it.estimatedMah }
        val currentTotal = current.values.sum()
        val todayKey = dayKey(nowMs)
        val isReset = state.lastRawTotalMah > 10f && currentTotal + 5f < state.lastRawTotalMah * 0.7f
        val day = state.daily.getOrPut(todayKey) { linkedMapOf() }
        if (state.daily.size == 1 && state.lastRawPkgMah.isEmpty()) {
            // First observation on this install: seed today with the current counters.
            for ((pkg, mah) in current) if (mah > 0f) day[pkg] = mah
        } else {
            for ((pkg, mah) in current) {
                val previous = if (isReset) 0f else state.lastRawPkgMah[pkg] ?: 0f
                val delta = (mah - previous).coerceAtLeast(0f)
                if (delta > 0f) day[pkg] = (day[pkg] ?: 0f) + delta
            }
        }
        state.lastRawPkgMah = current.toMutableMap()
        state.lastRawTotalMah = currentTotal
        state.lastCharge = current.toMutableMap()
        val cutoff = Calendar.getInstance().apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_YEAR, -(MAX_DAYS - 1))
        }.timeInMillis
        state.daily.entries.removeAll { entry ->
            val date = try {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(entry.key)?.time ?: 0L
            } catch (_: Throwable) {
                0L
            }
            date < startOfDay(cutoff)
        }
        prefs.edit().putString(KEY_JSON, writeState(state)).apply()
        return buildSnapshot(state, labels)
    }

    fun readSnapshot(context: Context, labels: Map<String, String>): AppBatteryHistorySnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return buildSnapshot(readState(prefs.getString(KEY_JSON, null)), labels)
    }

    private fun buildSnapshot(state: State, labels: Map<String, String>): AppBatteryHistorySnapshot {
        fun listOf(map: Map<String, Float>): List<AppBatteryHistoryEntry> {
            val total = map.values.sum().coerceAtLeast(0.001f)
            return map.filterValues { it > 0f }.map { (pkg, mah) ->
                AppBatteryHistoryEntry(pkg, labels[pkg] ?: pkg, mah, mah / total * 100f)
            }.sortedByDescending { it.drainMah }
        }
        val weekMap = linkedMapOf<String, Float>()
        for (day in state.daily.values) {
            for ((pkg, mah) in day) weekMap[pkg] = (weekMap[pkg] ?: 0f) + mah
        }
        val todayKey = dayKey(System.currentTimeMillis())
        return AppBatteryHistorySnapshot(
            lastCharge = listOf(state.lastCharge),
            today = listOf(state.daily[todayKey].orEmpty()),
            week = listOf(weekMap),
        )
    }

    private fun dayKey(ms: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))

    private fun startOfDay(ms: Long): Long = Calendar.getInstance().apply {
        timeInMillis = ms
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun readState(raw: String?): State {
        if (raw.isNullOrBlank()) return State()
        return try {
            val root = JSONObject(raw)
            val state = State()
            val rawObj = root.optJSONObject("lastRawPkgMah") ?: JSONObject()
            for (key in rawObj.keys()) {
                val value = rawObj.optDouble(key, 0.0).toFloat()
                if (value > 0f) state.lastRawPkgMah[key] = value
            }
            state.lastRawTotalMah = root.optDouble("lastRawTotalMah", 0.0).toFloat()
            val lastObj = root.optJSONObject("lastCharge") ?: JSONObject()
            for (key in lastObj.keys()) {
                val value = lastObj.optDouble(key, 0.0).toFloat()
                if (value > 0f) state.lastCharge[key] = value
            }
            val dailyObj = root.optJSONObject("daily") ?: JSONObject()
            for (date in dailyObj.keys()) {
                val dayObj = dailyObj.optJSONObject(date) ?: continue
                val day = linkedMapOf<String, Float>()
                for (pkg in dayObj.keys()) {
                    val value = dayObj.optDouble(pkg, 0.0).toFloat()
                    if (value > 0f) day[pkg] = value
                }
                if (day.isNotEmpty()) state.daily[date] = day
            }
            state
        } catch (_: Throwable) {
            State()
        }
    }

    private fun writeState(state: State): String {
        val root = JSONObject()
        root.put("lastRawTotalMah", state.lastRawTotalMah.toDouble())
        root.put("lastRawPkgMah", JSONObject(state.lastRawPkgMah.mapValues { it.value.toDouble() }))
        root.put("lastCharge", JSONObject(state.lastCharge.mapValues { it.value.toDouble() }))
        root.put("daily", JSONObject(state.daily.mapValues { (_, day) ->
            JSONObject(day.mapValues { it.value.toDouble() })
        }))
        return root.toString()
    }
}
