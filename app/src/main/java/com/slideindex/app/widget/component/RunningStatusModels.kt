package com.slideindex.app.widget.component

import androidx.annotation.StringRes
import com.slideindex.app.R

/**
 * 「运行情况」微件的特权执行通道。
 */
enum class PrivilegeChannel(@StringRes val labelRes: Int) {
    SHIZUKU(R.string.running_status_channel_shizuku),
    ROOT(R.string.running_status_channel_root),
    NONE(R.string.running_status_channel_none),
}

/**
 * 进程分类（顺序即默认分组排序优先级：应用 → 后台 → 系统）。
 */
enum class ProcessCategory(@StringRes val labelRes: Int) {
    APP(R.string.running_status_category_app),
    BACKGROUND(R.string.running_status_category_background),
    SYSTEM(R.string.running_status_category_system),
}

/**
 * 单个进程采样信息。
 */
data class RunningProcess(
    val packageName: String,
    val name: String,
    val pid: Int,
    val state: String,
    val threads: Int,
    val cpuPercent: Float,
    val memoryMb: Float,
    val isRecentTask: Boolean,
    val isSystem: Boolean,
    val isForeground: Boolean,
    val uid: Int,
    val category: ProcessCategory,
    val hasAppIcon: Boolean,
    /** zRAM 换出量（/proc/<pid>/status 的 VmSwap），未知时保持 0。 */
    val swapMb: Float = 0f,
    /** 原版 PSS（dumpsys meminfo，未扣 VmSwap）；PSS 不可用时为 0。 */
    val pssMb: Float = 0f,
)

/**
 * 按包名聚合后的进程组（父行 + 子进程列表）。
 */
data class ProcessGroup(
    val packageName: String,
    val summary: RunningProcess,
    val children: List<RunningProcess>,
)

/**
 * 运行情况完整快照（不可变对象，作为 UI 唯一数据源）。
 */
data class RunningStatusSnapshot(
    val totalCpuPercent: Float,
    val totalMemUsedMb: Float,
    val totalMemMaxMb: Float,
    val memPercent: Float,
    val cpuHistory: List<Float>,
    val topHogs: List<RunningProcess>,
    val processes: List<RunningProcess>,
    val channel: PrivilegeChannel,
    val topPackage: String,
    /** 进程 memoryMb 是否来自 PSS；false 时表示运行情况微件降级使用 RSS。 */
    val memoryIsPss: Boolean = false,
)
