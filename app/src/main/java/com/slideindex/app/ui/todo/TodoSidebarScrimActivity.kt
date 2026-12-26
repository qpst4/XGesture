package com.slideindex.app.ui.todo

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.core.view.WindowCompat
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme

/**
 * “仅侧边栏区域”毛玻璃模式下的全屏透明遮罩。
 * 真正的侧边栏是上层一个只有侧边栏大小的 Activity 窗口，因此 FLAG_BLUR_BEHIND 只模糊该窗口背后；
 * 这里负责全屏遮罩和点击空白关闭。
 */
class TodoSidebarScrimActivity : ComponentActivity() {
    private val panelLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { finish() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.attributes = window.attributes.apply {
            gravity = Gravity.CENTER
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.MATCH_PARENT
            dimAmount = 0f
        }
        setContent {
            OverlayAwareModuleTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ComposeColor.Black.copy(alpha = 0.28f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { dismissPanel() },
                )
            }
        }
        val blurPath = intent.getStringExtra(TodoSidebarActivity.EXTRA_BLUR_IMAGE_PATH)
        panelLauncher.launch(
            Intent(this, TodoSidebarActivity::class.java).apply {
                putExtra(TodoSidebarActivity.EXTRA_PANEL_ONLY, true)
                if (blurPath != null) putExtra(TodoSidebarActivity.EXTRA_BLUR_IMAGE_PATH, blurPath)
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
        )
    }

    private fun dismissPanel() {
        startActivity(
            Intent(this, TodoSidebarActivity::class.java).apply {
                action = TodoSidebarActivity.ACTION_DISMISS
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
        )
    }
}
