package com.slideindex.app.service

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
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
 * 不进最近任务、不占用底层任务栈；窗口不接收触摸也不抢焦点，交互与返回键
 * 都留给浮层面板和底层 App。
 */
class VolumeWriteBridgeActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        )
        DirectVolumeAdjust.onBridgeCreated(this)
    }

    override fun onResume() {
        super.onResume()
        DirectVolumeAdjust.onBridgeVisible(this)
    }

    override fun onPause() {
        DirectVolumeAdjust.onBridgeHidden(this)
        super.onPause()
    }

    override fun onDestroy() {
        DirectVolumeAdjust.onBridgeDestroyed(this)
        super.onDestroy()
    }

}
