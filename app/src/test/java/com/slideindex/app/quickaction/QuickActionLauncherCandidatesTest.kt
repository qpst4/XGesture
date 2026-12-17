package com.slideindex.app.quickaction

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 「系统扫码 / 快速分享」候选入口的顺序约束：扫码先走厂商入口再落到 GMS / ZXing；
 * 快速分享先走 GMS 的统一入口，再退到三星 / 小米的应用入口。
 */
class QuickActionLauncherCandidatesTest {

    @Test
    fun qrScanCandidatesKeepOemThenGmsThenZxingOrder() {
        val actual = QrScanActionLauncher.candidates.map {
            it.action ?: "${it.componentPackage}/${it.componentClass}"
        }
        assertEquals(
            listOf(
                "coloros.intent.action.CAMERA_SCANNER",
                "coloros.intent.action.SCANNER_MAIN_PAGE",
                "com.sec.android.app.camera.action.SCAN_QR_CODE",
                "com.sec.android.app.camera.action.QR_SCANNER_MODE",
                "miui.intent.action.scanbarcode",
                "com.huawei.scanner/com.huawei.scanner.view.ScannerActivity",
                "com.google.android.gms.mlkit_barcode_ui.SCAN_QR_CODE",
                "com.google.zxing.client.android.SCAN",
            ),
            actual,
        )
        assertEquals("QR_CODE_MODE", QrScanActionLauncher.candidates.last().scanMode)
    }

    @Test
    fun quickShareCandidatesTryGmsUnifiedBeforeVendorApps() {
        val actual = QuickShareActionLauncher.candidates.map { candidate ->
            when (candidate) {
                is QuickShareActionLauncher.Candidate.ActivityAction ->
                    "${candidate.packageName}/${candidate.action}"
                is QuickShareActionLauncher.Candidate.LauncherPackage ->
                    candidate.packageName
            }
        }
        assertEquals(
            listOf(
                "com.google.android.gms/com.google.android.gms.nearby.sharing.UNIFIED",
                "com.samsung.android.app.sharelive",
                "com.miui.mishare.connectivity",
            ),
            actual,
        )
    }
}
