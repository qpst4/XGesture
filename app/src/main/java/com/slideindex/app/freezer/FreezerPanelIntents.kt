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
     * 直接复用桌面入口 Intent（保留 action / category 与 component）再装 flags / extra；
     * 不要改写成 `Intent().setComponent(launcher.component)`：一旦解析失败 component 为空，
     * 会得到没有 action / package / category 的空 Intent，启动时照样抛异常。
     */
    fun manageApps(context: Context): Intent {
        val launcher = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(Intent.ACTION_MAIN)
                .setPackage(context.packageName)
                .addCategory(Intent.CATEGORY_LAUNCHER)
        return launcher.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(MainActivity.EXTRA_NAV_ROUTE, MainActivity.NAV_ROUTE_EXTENSION_FREEZER_APPS)
        }
    }
}
