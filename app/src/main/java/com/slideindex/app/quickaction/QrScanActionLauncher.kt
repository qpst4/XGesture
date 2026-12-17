package com.slideindex.app.quickaction

import android.content.Context
import android.content.Intent
import android.util.Log
import com.slideindex.app.R

/**
 * 「系统扫码」动作的 Launcher：按优先级尝试设备上已有的扫码器，本应用不内置扫码实现。
 *
 * 候选顺序：ColorOS → 三星 → MIUI → 华为 → Google Play 服务 ML Kit 扫码界面（Pixel 等
 * GMS 设备）→ ZXing。前四家是厂商私有入口，ML Kit / ZXing 的 action 也都是未公开约定，
 * 系统升级后可能失效；无可用扫码器时 Toast 提示。
 */
object QrScanActionLauncher {
    private const val TAG = "QrScanActionLauncher"
    private const val ZXING_SCAN_MODE_EXTRA = "SCAN_MODE"
    private const val ZXING_QR_MODE = "QR_CODE_MODE"

    /** 一条候选的 Intent 规格（纯数据：顺序即优先级，未公开 action 集中在这里）。 */
    internal data class Candidate(
        val action: String? = null,
        val componentPackage: String? = null,
        val componentClass: String? = null,
        val scanMode: String? = null,
    )

    internal val candidates: List<Candidate> = listOf(
        // OPPO / ColorOS
        Candidate("coloros.intent.action.CAMERA_SCANNER"),
        Candidate("coloros.intent.action.SCANNER_MAIN_PAGE"),
        // 三星 One UI：直接进相机扫码模式
        Candidate("com.sec.android.app.camera.action.SCAN_QR_CODE"),
        Candidate("com.sec.android.app.camera.action.QR_SCANNER_MODE"),
        // 小米 / MIUI
        Candidate("miui.intent.action.scanbarcode"),
        // 华为智慧视觉（没有公开 action，EMUI 框架直接拉起该组件）
        Candidate(
            componentPackage = "com.huawei.scanner",
            componentClass = "com.huawei.scanner.view.ScannerActivity",
        ),
        // Google Play 服务 ML Kit 扫码界面（Pixel / GMS 设备）
        Candidate("com.google.android.gms.mlkit_barcode_ui.SCAN_QR_CODE"),
        // 用户自行安装的 ZXing 扫码 App
        Candidate(
            action = "com.google.zxing.client.android.SCAN",
            scanMode = ZXING_QR_MODE,
        ),
    )

    private fun Candidate.toIntent(): Intent =
        if (componentPackage != null && componentClass != null) {
            Intent().setClassName(componentPackage, componentClass)
        } else {
            Intent(action)
        }.apply {
            if (scanMode != null) putExtra(ZXING_SCAN_MODE_EXTRA, scanMode)
        }

    fun open(context: Context): Boolean {
        val appContext = context.applicationContext
        val pm = appContext.packageManager
        for (candidate in candidates) {
            val intent = runCatching { candidate.toIntent() }.getOrNull() ?: continue
            // 先确认设备上有处理者，避免无谓地走后台启动兜底。
            val hasHandler = runCatching { pm.resolveActivity(intent, 0) }.getOrNull() != null
            if (!hasHandler) continue
            if (ExternalActivityLauncher.start(appContext, intent, TAG)) {
                Log.i(TAG, "opened ${candidate.action ?: candidate.componentClass}")
                return true
            }
        }
        Log.w(TAG, "no QR scanner available")
        ExternalActivityLauncher.toast(
            appContext,
            appContext.getString(R.string.gesture_action_qr_scan_unavailable),
        )
        return false
    }
}
