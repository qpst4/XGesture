package com.slideindex.app.settings

import com.slideindex.app.floatball.FloatBallGestureCodec
import com.slideindex.app.floatball.FloatBallGestureType
import com.slideindex.app.gesture.GestureAction

/**
 * 「悬浮球手势 → 按应用独立」的存储编解码（与触钮的「按应用分档」完全无关）。
 *
 * ## 语义
 *
 * - 没有记录的 App **跟随全局** `floatBallGestureActions`；
 * - 有记录的 App 用自己那份整片动作表，不再跟随全局；
 * - 只存 16 个动作绑定，不存位置 / 外观 / 显隐 / 取词面板（那些仍是全局）。
 *
 * ## 格式
 *
 * 一个 App 的一个手势一条记录：`fbg1\u001F<包名>\u001F<FloatBallGestureCodec 编码>`
 *
 * 包名不会包含 `\u001F`；动作正文整个放在最后一段，所以正文里的任何控制字符都不会被切开
 * （与 `GestureProfileCodec` 的规则同一套教训）。
 */
object FloatBallAppGestureOverridesCodec {
    private const val SEP = "\u001F"
    private const val VERSION = "fbg1"

    fun encode(
        overrides: Map<String, Map<FloatBallGestureType, GestureAction>>,
    ): Set<String> = buildSet {
        for ((packageName, actions) in overrides) {
            if (packageName.isBlank() || packageName.contains(SEP)) continue
            for ((type, action) in actions) {
                add("$VERSION$SEP$packageName$SEP${FloatBallGestureCodec.encode(type, action)}")
            }
        }
    }

    fun decode(raw: Set<String>): Map<String, Map<FloatBallGestureType, GestureAction>> {
        val result = LinkedHashMap<String, MutableMap<FloatBallGestureType, GestureAction>>()
        for (entry in raw) {
            val versionEnd = entry.indexOf(SEP)
            if (versionEnd <= 0 || entry.substring(0, versionEnd) != VERSION) continue
            val packageEnd = entry.indexOf(SEP, versionEnd + 1)
            if (packageEnd <= versionEnd + 1) continue
            val packageName = entry.substring(versionEnd + 1, packageEnd)
            if (packageName.isBlank()) continue
            val decoded = FloatBallGestureCodec.decode(entry.substring(packageEnd + 1)) ?: continue
            result.getOrPut(packageName) { LinkedHashMap() }[decoded.first] = decoded.second
        }
        return result
    }
}

/**
 * 前台命中某个 App 的独立球手势时，把它整份贴到设置上；没有记录 = 原样返回（跟随全局）。
 *
 * 与 `withActiveGestureProfile` 是**两个独立维度**：触钮来自档，球手势来自 App 覆盖表，
 * 互不影响。合成顺序无所谓（两者写的是不同的字段）。
 */
fun AppSettings.withActiveFloatBallAppGestures(foregroundPackage: String?): AppSettings {
    val actions = foregroundPackage
        ?.takeIf { it.isNotBlank() }
        ?.let { floatBallAppGestureActions[it] }
        ?: return this
    return copy(floatBall = floatBall.copy(floatBallGestureActions = actions))
}

/** 编辑某个 App 的独立球手势时，materialize 出「全局 + 该 App 覆盖」的副本。 */
fun AppSettings.materializeFloatBallAppGestures(packageName: String): AppSettings =
    withActiveFloatBallAppGestures(packageName)
