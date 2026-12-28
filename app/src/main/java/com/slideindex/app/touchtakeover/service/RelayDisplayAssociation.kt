package com.slideindex.app.touchtakeover.service

import android.os.IBinder
import android.util.Log

/**
 * Android 15+ 多显示器关联：把虚拟中继触摸屏的 descriptor 绑定到目标显示器的 uniqueId。
 * 旧版本无此隐藏 API 时安全降级为空操作。
 */
internal object RelayDisplayAssociation {
    private const val TAG = "RelayDisplayAssoc"

    private val inputManager: Any? by lazy {
        runCatching {
            val sm = Class.forName("android.os.ServiceManager")
            val binder = sm.getMethod("getService", String::class.java).invoke(null, "input") as? IBinder
                ?: return@runCatching null
            Class.forName("android.hardware.input.IInputManager\$Stub")
                .getMethod("asInterface", IBinder::class.java)
                .invoke(null, binder)
        }.getOrNull()
    }

    fun addAssociation(descriptor: String, displayUniqueId: String): Boolean {
        val mgr = inputManager ?: return false
        return runCatching {
            val method = mgr.javaClass.getMethod(
                "addUniqueIdAssociationByDescriptor",
                String::class.java,
                String::class.java,
            )
            method.invoke(mgr, descriptor, displayUniqueId)
            true
        }.onFailure {
            Log.d(TAG, "addUniqueIdAssociationByDescriptor unavailable: ${it.message}")
        }.getOrDefault(false)
    }

    fun removeAssociation(descriptor: String) {
        val mgr = inputManager ?: return
        runCatching {
            val method = mgr.javaClass.getMethod(
                "removeUniqueIdAssociationByDescriptor",
                String::class.java,
            )
            method.invoke(mgr, descriptor)
        }
    }
}
