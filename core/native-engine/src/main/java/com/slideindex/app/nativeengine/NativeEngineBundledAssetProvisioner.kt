package com.slideindex.app.nativeengine

import android.content.Context
import java.io.File

/** 只负责读取签名 APK 内的包，校验目录及安装路径和远程包共用。 */
internal class NativeEngineBundledAssetProvisioner(private val context: Context) {
    private val bundled by lazy {
        context.assets.list("bundled-native-engine").orEmpty().toSet()
    }

    fun contains(id: String) = "$id.zip" in bundled

    fun copyTo(id: String, target: File) {
        context.assets.open("bundled-native-engine/$id.zip").use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
    }
}
