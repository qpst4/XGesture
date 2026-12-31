package com.slideindex.app.freezer

import android.content.Context
import android.content.Intent
import com.slideindex.app.MainActivity

object FreezerPanelIntents {
    fun openPanel(context: Context): Intent =
        Intent(context, FreezerPanelActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /**
     * 打开「冰箱 → 管理应用」页。
     *
     * ⚠️ 不能写死 `Intent(context, MainActivity::class.java)`：图标主题会把桌面入口切到
     * `MainActivityLime` / `MainActivityHole` / … 这些子类上，基础 `MainActivity` 在
     * PackageManager 里是 disabled 的，显式启动它会抛 `ActivityNotFoundException`。
     * 这里只取「当前启用的桌面入口」的 component，再自己装 flags / extra，语义与原来一致。
     */
    fun manageApps(context: Context): Intent {
        val launcher = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(Intent.ACTION_MAIN)
                .setPackage(context.packageName)
                .addCategory(Intent.CATEGORY_LAUNCHER)
        return Intent().setComponent(launcher.component).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(MainActivity.EXTRA_NAV_ROUTE, MainActivity.NAV_ROUTE_EXTENSION_FREEZER_APPS)
        }
    }
}
