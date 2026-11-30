package com.slideindex.app.ui.actionconfig

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import com.slideindex.app.gesture.GestureAction

/**
 * 在独立页面里打开 [ActionConfigActivity] 并接收配置后的动作。
 * MainNavHost 内的入口继续走 `QuickWheelActionConfig` / `QuickLauncherActionConfig` 路由。
 */
@Composable
fun rememberActionConfigLauncher(
    onPicked: (GestureAction) -> Unit,
): ActivityResultLauncher<Intent> = rememberLauncherForActivityResult(
    ActivityResultContracts.StartActivityForResult(),
) { result ->
    if (result.resultCode == android.app.Activity.RESULT_OK) {
        ActionConfigActivity.parseResult(result.data)?.let(onPicked)
    }
}
