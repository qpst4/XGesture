package com.slideindex.app.widget.component

/**
 * 「运行情况」微件的特权执行通道。
 */
enum class PrivilegeChannel(val label: String) {
    SHIZUKU("Shizuku"),
    ROOT("Root"),
    NONE("基础模式"),
}

/**
 * 进程分类（顺序即默认分组排序优先级：应用 → 后台 → 系统）。
 */
enum class ProcessCategory(val label: String) {
    APP("应用"),
    BACKGROUND("后台"),
    SYSTEM("系统"),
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
)
