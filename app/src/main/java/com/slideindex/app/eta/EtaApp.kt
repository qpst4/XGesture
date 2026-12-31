package com.slideindex.app.eta

import android.content.Context
import com.slideindex.app.eta.agent.magpie.MagpieGatewayHost
import com.slideindex.app.eta.core.AppStrings
import com.slideindex.app.eta.data.datastore.SettingsDataStore
import com.slideindex.app.eta.data.repository.ProviderRepository

/**
 * Eta 源实现中通过 `EtaApp.serviceInstance` 拿到 Xposed RemotePreferences 服务。
 * 当前应用没有需要同步的 Agent 独立进程，保留该入口为 null，原调用点无需改写。
 */
internal object EtaApp {
    val serviceInstance: Any? = null
}

/** 模型提供商子系统的进程级初始化；必须在 Application.onCreate 中调用一次。 */
internal object EtaProviderRuntime {
    fun init(context: Context) {
        AppStrings.init(context)
        SettingsDataStore.init(context)
        ProviderRepository.init(context)
        MagpieGatewayHost.initialize(context)
    }
}
