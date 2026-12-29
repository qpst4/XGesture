package com.slideindex.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Process
import android.util.Log
import com.slideindex.app.util.TaskManagerUtil
import org.json.JSONArray
import org.json.JSONObject

/**
 * 宿主微件（AppWidget）备份清单与换机/重装后静默回绑辅助类。
 *
 * 导出时为每个系统微件补齐 `ComponentName`（包名/类名）；导入时优先尝试静默绑定
 * （`bindAppWidgetIdIfAllowed`，必要时借助 Shizuku/Root 执行 `appwidget grantbind`）；
 * 无法静默绑定或需要配置页的微件保留 `packageName`/`className`，由画布渲染「点击恢复微件」占位卡一键重绑。
 */
object HostedWidgetBackupHelper {

    private const val TAG = "HostedWidgetBackup"
    private const val SCHEMA_VERSION = 1

    data class ManifestEntry(
        val pageId: Long,
        val oldWidgetId: Int,
        val packageName: String,
        val className: String,
        val label: String,
        val spanX: Int,
        val spanY: Int,
    ) {
        fun componentName(): ComponentName? =
            if (packageName.isNotBlank() && className.isNotBlank()) {
                ComponentName(packageName, className)
            } else {
                null
            }
    }

    fun exportManifestJson(context: Context, pages: List<WidgetPanelPage>): String? {
        val entries = collectManifestEntries(context, pages)
        if (entries.isEmpty()) return null
        return encodeManifestEntries(entries)
    }

    internal fun encodeManifestEntries(entries: List<ManifestEntry>): String {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject().apply {
                    put("pageId", entry.pageId)
                    put("oldWidgetId", entry.oldWidgetId)
                    put("packageName", entry.packageName)
                    put("className", entry.className)
                    put("label", entry.label)
                    put("spanX", entry.spanX)
                    put("spanY", entry.spanY)
                },
            )
        }
        return JSONObject().apply {
            put("version", SCHEMA_VERSION)
            put("widgets", array)
        }.toString()
    }

    fun parseManifestJson(raw: String): List<ManifestEntry> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val root = JSONObject(raw)
            val array = root.optJSONArray("widgets") ?: return emptyList()
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val pkg = obj.optString("packageName").trim()
                    val cls = obj.optString("className").trim()
                    if (pkg.isEmpty() || cls.isEmpty()) continue
                    add(
                        ManifestEntry(
                            pageId = obj.optLong("pageId", 1L),
                            oldWidgetId = obj.optInt("oldWidgetId", AppWidgetManager.INVALID_APPWIDGET_ID),
                            packageName = pkg,
                            className = cls,
                            label = obj.optString("label"),
                            spanX = obj.optInt("spanX", 2).coerceAtLeast(1),
                            spanY = obj.optInt("spanY", 2).coerceAtLeast(1),
                        ),
                    )
                }
            }
        }.getOrElse {
            Log.w(TAG, "parseManifestJson failed: ${it.message}")
            emptyList()
        }
    }

    fun collectManifestEntries(context: Context, pages: List<WidgetPanelPage>): List<ManifestEntry> {
        return buildList {
            pages.forEach { page ->
                page.items.forEach { item ->
                    if (item.itemType != ITEM_TYPE_WIDGET) return@forEach
                    val info = WidgetPopupHost.providerInfo(context, item.appWidgetId)
                    val pkg = info?.provider?.packageName?.takeIf { it.isNotBlank() } ?: item.packageName
                    val cls = info?.provider?.className?.takeIf { it.isNotBlank() } ?: item.className
                    if (pkg.isBlank() || cls.isBlank()) return@forEach
                    val resolvedLabel = item.label.ifBlank {
                        info?.loadLabel(context.packageManager)?.toString().orEmpty()
                    }
                    add(
                        ManifestEntry(
                            pageId = page.id,
                            oldWidgetId = item.appWidgetId,
                            packageName = pkg,
                            className = cls,
                            label = resolvedLabel,
                            spanX = item.spanX,
                            spanY = item.spanY,
                        ),
                    )
                }
            }
        }
    }

    /**
     * 备份恢复后调用：把失效的系统微件 ID 尝试静默重绑，无法静默绑定的补全 `packageName`/`className`
     * 以便画布呈现一键恢复占位卡。
     */
    fun rebindPagesAfterImport(
        context: Context,
        pages: List<WidgetPanelPage>,
        manifestRaw: String,
    ): List<WidgetPanelPage> {
        val manifest = parseManifestJson(manifestRaw)
        if (pages.isEmpty()) return pages
        val byPageAndOldId = manifest.associateBy { it.pageId to it.oldWidgetId }
        val byOldId = manifest.associateBy { it.oldWidgetId }

        WidgetPopupHost.startListening(context)
        val manager = WidgetPopupHost.appWidgetManager(context)
        var grantBindAttempted = false

        return pages.map { page ->
            val updatedItems = page.items.map { item ->
                if (item.itemType != ITEM_TYPE_WIDGET) return@map item
                val entry = byPageAndOldId[page.id to item.appWidgetId] ?: byOldId[item.appWidgetId]
                val pkg = item.packageName.ifBlank { entry?.packageName.orEmpty() }
                val cls = item.className.ifBlank { entry?.className.orEmpty() }
                val label = item.label.ifBlank { entry?.label.orEmpty() }
                val existingInfo = WidgetPopupHost.providerInfo(context, item.appWidgetId)

                if (existingInfo != null &&
                    (pkg.isBlank() || existingInfo.provider.packageName == pkg)
                ) {
                    return@map item.copy(
                        packageName = existingInfo.provider.packageName,
                        className = existingInfo.provider.className,
                        label = label.ifBlank {
                            existingInfo.loadLabel(context.packageManager)?.toString().orEmpty()
                        },
                    )
                }

                if (pkg.isBlank() || cls.isBlank()) {
                    return@map item
                }

                val provider = ComponentName(pkg, cls)
                val newId = runCatching { WidgetPopupHost.allocateAppWidgetId(context) }
                    .getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)
                if (newId == AppWidgetManager.INVALID_APPWIDGET_ID) {
                    return@map item.copy(packageName = pkg, className = cls, label = label)
                }

                var bound = runCatching { manager.bindAppWidgetIdIfAllowed(newId, provider) }
                    .getOrDefault(false)
                if (!bound && !grantBindAttempted && TaskManagerUtil.hasPermission()) {
                    grantBindAttempted = true
                    val userId = Process.myUserHandle().hashCode().coerceAtLeast(0)
                    runCatching {
                        TaskManagerUtil.runShellCommand(
                            "appwidget",
                            "grantbind",
                            "--package",
                            context.packageName,
                            "--user",
                            userId.toString(),
                        )
                    }
                    bound = runCatching { manager.bindAppWidgetIdIfAllowed(newId, provider) }
                        .getOrDefault(false)
                }

                val newInfo = if (bound) WidgetPopupHost.providerInfo(context, newId) else null
                if (bound && newInfo != null && newInfo.configure == null) {
                    Log.i(TAG, "Silently rebound widget ${item.appWidgetId} -> $newId ($pkg/$cls)")
                    item.copy(
                        appWidgetId = newId,
                        packageName = pkg,
                        className = cls,
                        label = label.ifBlank {
                            newInfo.loadLabel(context.packageManager)?.toString().orEmpty()
                        },
                    )
                } else {
                    WidgetPopupHost.deleteAppWidgetId(context, newId)
                    item.copy(
                        packageName = pkg,
                        className = cls,
                        label = label,
                    )
                }
            }
            page.copy(items = updatedItems)
        }
    }
}
