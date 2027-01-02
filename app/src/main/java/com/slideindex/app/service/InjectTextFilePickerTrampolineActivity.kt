package com.slideindex.app.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.slideindex.app.util.TrampolineResultPort
import java.util.UUID

/**
 * 注入文本附件路径选择的中转 Activity。
 *
 * 悬浮面板的 ComposeView 没有 ActivityResultRegistryOwner，不能直接
 * rememberLauncherForActivityResult；这里打开系统文件管理器，拿到 content:// 后
 * 申请持久读权限，再把 URI 字符串通过 TrampolineResultPort 回传给编辑器。
 */
class InjectTextFilePickerTrampolineActivity : ComponentActivity() {
    private var delivered = false

    private val picker = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }.onFailure { Log.w(TAG, "takePersistableUriPermission failed", it) }
        }
        deliver(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching {
            picker.launch(arrayOf("*/*"))
        }.onFailure {
            Log.w(TAG, "open document picker failed", it)
            deliver(null)
        }
    }

    private fun deliver(uri: Uri?) {
        if (delivered) return
        delivered = true
        val token = intent.getStringExtra(TrampolineResultPort.EXTRA_TOKEN).orEmpty()
        TrampolineResultPort.deliver(
            this,
            token,
            Bundle().apply {
                putString(EXTRA_PATH, uri?.toString())
                putBoolean(TrampolineResultPort.EXTRA_CANCELLED, uri == null)
            },
        )
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        private const val TAG = "InjectTextFilePicker"
        private const val EXTRA_PATH = "inject_text_file_picker_path"

        /** 从设置页或悬浮编辑器打开系统文件管理器；取消或失败回传 null。 */
        fun launch(context: Context, onPicked: (String?) -> Unit) {
            val appContext = context.applicationContext
            val token = UUID.randomUUID().toString()
            TrampolineResultPort.register(appContext, token) { payload ->
                onPicked(payload.getString(EXTRA_PATH))
            }
            val intent = Intent(appContext, InjectTextFilePickerTrampolineActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(TrampolineResultPort.EXTRA_TOKEN, token)
            }
            runCatching { appContext.startActivity(intent) }.onFailure {
                TrampolineResultPort.clearToken(token)
                onPicked(null)
            }
        }
    }
}
