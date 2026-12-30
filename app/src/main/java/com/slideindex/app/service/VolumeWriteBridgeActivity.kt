package com.slideindex.app.service

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import com.slideindex.app.util.DirectVolumeAdjust

/**
 * 音量写入前台桥（Android 17 后台音频强化的豁免入口）。
 *
 * 后台音频强化要求 `setStreamVolume` 来自可见 Activity 或具备 WIU 能力的前台服务；
 * 我们的音量面板是悬浮窗，没有可见 Activity，ColorOS 等启用强制阻断的 ROM 会静默忽略绝对写入，
 * 只能退化为 10 级 `adjustStreamVolume` 步进。
 *
 * 本 Activity 只在「绝对写入连续被忽略」时按需拉起，面板期间保持透明可见，
 * 停止调节后由 [DirectVolumeAdjust] 超时自动释放；正常 ROM 不会启动它。
 * 不进最近任务、不占用底层任务栈、不拦截底层 App 的返回键。
 */
class VolumeWriteBridgeActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DirectVolumeAdjust.onBridgeCreated(this)
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    // 立刻释放桥并把返回键交还底层 App，不吞掉用户的返回操作。
                    DirectVolumeAdjust.releaseBridgeNow()
                    finish()
                    @Suppress("DEPRECATION")
                    overridePendingTransition(0, 0)
                }
            },
        )
    }

    override fun onResume() {
        super.onResume()
        DirectVolumeAdjust.onBridgeVisible()
    }

    override fun onPause() {
        DirectVolumeAdjust.onBridgeHidden()
        super.onPause()
    }

    override fun onDestroy() {
        DirectVolumeAdjust.onBridgeDestroyed(this)
        super.onDestroy()
    }

}
