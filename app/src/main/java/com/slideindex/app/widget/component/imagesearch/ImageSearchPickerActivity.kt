package com.slideindex.app.widget.component.imagesearch

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.slideindex.app.R

/**
 * 透明取图与外部分享中转 Activity：
 * - 外部通过 `ACTION_SEND` 分享图片时，提取 `EXTRA_STREAM` 并直接拉起以图搜图浮窗；
 * - 微件内点击「相册选图」拉起时，调用系统图片选择器选取后交付 [ImageSearchSessionBus]。
 */
class ImageSearchPickerActivity : ComponentActivity() {

    private var preferredProvider: WebImageSearchProvider? = null

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            ImageSearchSessionBus.launchOverlay(
                context = applicationContext,
                uri = uri,
                preferredProvider = preferredProvider,
            )
        }
        finishNoAnim()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferredProvider = intent.getStringExtra(EXTRA_PROVIDER_ID)
            ?.takeIf { it.isNotBlank() }
            ?.let(WebImageSearchProvider::fromId)

        if (intent?.action == Intent.ACTION_SEND) {
            val sharedUri = extractSendStreamUri(intent)
            if (sharedUri != null) {
                ImageSearchSessionBus.launchOverlay(
                    context = applicationContext,
                    uri = sharedUri,
                    preferredProvider = preferredProvider,
                )
            } else {
                Toast.makeText(this, R.string.image_search_pick_failed, Toast.LENGTH_SHORT).show()
            }
            finishNoAnim()
            return
        }

        runCatching {
            pickImageLauncher.launch("image/*")
        }.onFailure {
            Toast.makeText(this, R.string.image_search_pick_failed, Toast.LENGTH_SHORT).show()
            finishNoAnim()
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSendStreamUri(intent: Intent): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
    }

    @Suppress("DEPRECATION")
    private fun finishNoAnim() {
        finish()
        overridePendingTransition(0, 0)
    }

    companion object {
        private const val EXTRA_PROVIDER_ID = "extra_provider_id"

        fun start(context: Context, provider: WebImageSearchProvider? = null) {
            val intent = Intent(context, ImageSearchPickerActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (provider != null) {
                    putExtra(EXTRA_PROVIDER_ID, provider.id)
                }
            }
            runCatching { context.startActivity(intent) }
        }
    }
}
