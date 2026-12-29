package com.slideindex.app.widget

import android.content.Context
import com.slideindex.app.R

object WidgetPanelMutator {
  private fun upsertWithAutoExpandRows(
    page: WidgetPanelPage,
    item: WidgetPanelItem,
  ): WidgetPanelPage {
    val updated = WidgetPanelGridLogic.upsertItem(page, item)
    val neededRows = updated.items.maxOfOrNull { it.y + it.spanY } ?: page.rowCount
    return if (neededRows > page.rowCount) updated.copy(rowCount = neededRows) else updated
  }

  fun addPage(pages: List<WidgetPanelPage>): List<WidgetPanelPage> {
    val effective = WidgetPanelDefaults.effectivePages(pages).toMutableList()
    val newId = (effective.maxOfOrNull { it.id } ?: 0L) + 1L
    effective.add(
      WidgetPanelPage(
        id = newId,
        columnCount = 5,
        rowCount = 20,
        visibleRowCount = 7,
        cellWidthPercent = 18,
      ),
    )
    return effective
  }

  /** 列表页拖动排序：只改顺序，页 id 不变，因此动作里的 panelId 引用不需要 remap。 */
  fun movePage(pages: List<WidgetPanelPage>, fromIndex: Int, toIndex: Int): List<WidgetPanelPage> {
    val effective = WidgetPanelDefaults.effectivePages(pages).toMutableList()
    if (fromIndex !in effective.indices || toIndex !in effective.indices || fromIndex == toIndex) {
      return effective
    }
    val moved = effective.removeAt(fromIndex)
    effective.add(toIndex, moved)
    return effective
  }

  fun removePage(pages: List<WidgetPanelPage>, pageIndex: Int): List<WidgetPanelPage>? {
    val effective = WidgetPanelDefaults.effectivePages(pages).toMutableList()
    if (effective.size <= 1) return null
    val index = pageIndex.coerceIn(0, effective.lastIndex)
    effective.removeAt(index)
    return effective
  }

  /**
   * 复制一个面板的布局规格（横竖屏尺寸、位置、背景透明度与模糊），不复制底层系统 appWidgetId 绑定，
   * 避免两个页面争抢同一个 AppWidgetHost 视图（#180）。
   */
  fun duplicatePageLayout(pages: List<WidgetPanelPage>, pageIndex: Int): List<WidgetPanelPage> {
    val effective = WidgetPanelDefaults.effectivePages(pages).toMutableList()
    if (pageIndex !in effective.indices) return effective
    val src = effective[pageIndex]
    val newId = (effective.maxOfOrNull { it.id } ?: 0L) + 1L
    val copy = src.copy(
      id = newId,
      name = if (src.name.isNotBlank()) "${src.name} (2)" else "",
      items = emptyList(),
    )
    effective.add(pageIndex + 1, copy)
    return effective
  }

  /**
   * 将指定面板的横竖屏尺寸、位置与外观规格统一应用到全部小组件面板（#180），
   * 保持各面板自身的名称与内部条目不变。
   */
  fun applyLayoutSpecToAll(pages: List<WidgetPanelPage>, sourceIndex: Int): List<WidgetPanelPage> {
    val effective = WidgetPanelDefaults.effectivePages(pages)
    if (sourceIndex !in effective.indices) return effective
    val src = effective[sourceIndex]
    return effective.map { page ->
      if (page.id == src.id) {
        page
      } else {
        page.copy(
          columnCount = src.columnCount,
          rowCount = maxOf(page.rowCount, src.rowCount),
          visibleRowCount = src.visibleRowCount,
          cellWidthDp = src.cellWidthDp,
          marginLeftDp = src.marginLeftDp,
          marginTopDp = src.marginTopDp,
          overlayAlpha = src.overlayAlpha,
          blurEnabled = src.blurEnabled,
          cellWidthPercent = src.cellWidthPercent,
          marginLeftPercent = src.marginLeftPercent,
          marginTopPercent = src.marginTopPercent,
          landDisplayRowCount = src.landDisplayRowCount,
          landCellWidthPercent = src.landCellWidthPercent,
          landMarginLeftPercent = src.landMarginLeftPercent,
          landMarginTopPercent = src.landMarginTopPercent,
        )
      }
    }
  }

  fun addWidgetToPage(
    context: Context,
    pages: List<WidgetPanelPage>,
    pageIndex: Int,
    appWidgetId: Int,
  ): List<WidgetPanelPage>? {
    val effective = WidgetPanelDefaults.effectivePages(pages)
    val index = pageIndex.coerceIn(0, effective.lastIndex)
    val page = effective[index]
    val info = WidgetPopupHost.providerInfo(context, appWidgetId)
    if (info == null) {
      android.util.Log.e("WidgetPanelMutator", "addWidgetToPage failed: providerInfo is null for id $appWidgetId")
      android.os.Handler(android.os.Looper.getMainLooper()).post {
        android.widget.Toast.makeText(
          context,
          context.getString(R.string.widget_panel_add_widget_failed),
          android.widget.Toast.LENGTH_LONG,
        ).show()
      }
      return null
    }
    val (rawSpanX, rawSpanY) = WidgetSpanUtil.spanFromProviderInfo(info)
    val spanX = rawSpanX.coerceIn(1, page.columnCount)
    val spanY = rawSpanY.coerceAtLeast(1)
    val slot = WidgetPanelGridLogic.findFirstFreeSlot(page, spanX, spanY)
    if (slot == null) {
      android.util.Log.e("WidgetPanelMutator", "addWidgetToPage failed: no slot for span $spanX x $spanY")
      return null
    }
    val label = WidgetPopupHost.labelFor(context, appWidgetId)
    val item = WidgetPanelItem(
      appWidgetId = appWidgetId,
      x = slot.first,
      y = slot.second,
      spanX = spanX,
      spanY = spanY,
      label = label,
      packageName = info.provider.packageName,
      className = info.provider.className,
    )
    val updatedPage = upsertWithAutoExpandRows(page, item)
    return effective.toMutableList().also { it[index] = updatedPage }
  }

  fun addAppToPage(
    context: Context,
    pages: List<WidgetPanelPage>,
    pageIndex: Int,
    packageName: String,
    className: String,
    label: String,
    cloneUserId: Int = 0,
  ): List<WidgetPanelPage>? {
    val effective = WidgetPanelDefaults.effectivePages(pages)
    val index = pageIndex.coerceIn(0, effective.lastIndex)
    val page = effective[index]
    val spanX = 1
    val spanY = 1
    val slot = WidgetPanelGridLogic.findFirstFreeSlot(page, spanX, spanY)
      ?: return null
    val syntheticId = -kotlin.math.abs(
      (System.currentTimeMillis() xor packageName.hashCode().toLong() xor cloneUserId.toLong()).toInt(),
    )
    val item = WidgetPanelItem(
      appWidgetId = syntheticId,
      x = slot.first,
      y = slot.second,
      spanX = spanX,
      spanY = spanY,
      label = label,
      itemType = ITEM_TYPE_APP,
      packageName = packageName,
      className = className,
      cloneUserId = cloneUserId,
    )
    val updatedPage = upsertWithAutoExpandRows(page, item)
    return effective.toMutableList().also { it[index] = updatedPage }
  }

  fun addShortcutToPage(
    context: Context,
    pages: List<WidgetPanelPage>,
    pageIndex: Int,
    packageName: String,
    shortcutId: String,
    label: String,
    intentUri: String,
  ): List<WidgetPanelPage>? {
    val effective = WidgetPanelDefaults.effectivePages(pages)
    val index = pageIndex.coerceIn(0, effective.lastIndex)
    val page = effective[index]
    val spanX = 1
    val spanY = 1
    val slot = WidgetPanelGridLogic.findFirstFreeSlot(page, spanX, spanY)
      ?: return null
    val syntheticId = -kotlin.math.abs((System.currentTimeMillis() xor (packageName + shortcutId).hashCode().toLong()).toInt())
    val item = WidgetPanelItem(
      appWidgetId = syntheticId,
      x = slot.first,
      y = slot.second,
      spanX = spanX,
      spanY = spanY,
      label = label,
      itemType = ITEM_TYPE_SHORTCUT,
      packageName = packageName,
      shortcutId = shortcutId,
      intentUri = intentUri,
    )
    val updatedPage = upsertWithAutoExpandRows(page, item)
    return effective.toMutableList().also { it[index] = updatedPage }
  }

  fun addActionToPage(
    context: Context,
    pages: List<WidgetPanelPage>,
    pageIndex: Int,
    actionPayload: String,
    label: String,
  ): List<WidgetPanelPage>? {
    val effective = WidgetPanelDefaults.effectivePages(pages)
    val index = pageIndex.coerceIn(0, effective.lastIndex)
    val page = effective[index]
    val spanX = 1
    val spanY = 1
    val slot = WidgetPanelGridLogic.findFirstFreeSlot(page, spanX, spanY)
      ?: return null
    val syntheticId = -kotlin.math.abs((System.currentTimeMillis() xor actionPayload.hashCode().toLong()).toInt())
    val item = WidgetPanelItem(
      appWidgetId = syntheticId,
      x = slot.first,
      y = slot.second,
      spanX = spanX,
      spanY = spanY,
      label = label,
      itemType = ITEM_TYPE_ACTION,
      intentUri = actionPayload,
    )
    val updatedPage = upsertWithAutoExpandRows(page, item)
    return effective.toMutableList().also { it[index] = updatedPage }
  }

  /**
   * 添加一个内置组件卡片（[ITEM_TYPE_COMPONENT]）。
   *
   * 与 [addWidgetToPage] 的区别：不绑定系统 AppWidget，只用负数合成 id 占位；
   * 尺寸默认 4×2（列×行），第一个能放下的空位。
   */
  fun addComponentToPage(
    context: Context,
    pages: List<WidgetPanelPage>,
    pageIndex: Int,
    componentType: String,
    label: String,
    spanX: Int = 4,
    spanY: Int = 2,
  ): List<WidgetPanelPage>? {
    val effective = WidgetPanelDefaults.effectivePages(pages)
    val index = pageIndex.coerceIn(0, effective.lastIndex)
    val page = effective[index]
    val slot = WidgetPanelGridLogic.findFirstFreeSlot(page, spanX, spanY) ?: return null
    val syntheticId = -kotlin.math.abs(
      (System.currentTimeMillis() xor (componentType + "|" + label).hashCode().toLong()).toInt(),
    )
    val item = WidgetPanelItem(
      appWidgetId = syntheticId,
      x = slot.first,
      y = slot.second,
      spanX = spanX,
      spanY = spanY,
      label = label,
      itemType = ITEM_TYPE_COMPONENT,
      componentType = componentType,
    )
    val updatedPage = upsertWithAutoExpandRows(page, item)
    return effective.toMutableList().also { it[index] = updatedPage }
  }

  fun removeActionFromPage(    pages: List<WidgetPanelPage>,
    pageIndex: Int,
    actionPayload: String,
  ): List<WidgetPanelPage> {
    val effective = WidgetPanelDefaults.effectivePages(pages).toMutableList()
    val index = pageIndex.coerceIn(0, effective.lastIndex)
    val page = effective[index]
    val updatedItems = page.items.filterNot {
      it.itemType == ITEM_TYPE_ACTION && it.intentUri == actionPayload
    }
    effective[index] = page.copy(items = updatedItems)
    return effective
  }

  fun removeAppFromPage(
    pages: List<WidgetPanelPage>,
    pageIndex: Int,
    packageName: String,
    cloneUserId: Int = 0,
  ): List<WidgetPanelPage> {
    val effective = WidgetPanelDefaults.effectivePages(pages).toMutableList()
    val index = pageIndex.coerceIn(0, effective.lastIndex)
    val page = effective[index]
    val updatedItems = page.items.filterNot {
      it.itemType == ITEM_TYPE_APP && it.packageName == packageName && it.cloneUserId == cloneUserId
    }
    effective[index] = page.copy(items = updatedItems)
    return effective
  }

  fun removeShortcutFromPage(
    pages: List<WidgetPanelPage>,
    pageIndex: Int,
    packageName: String,
    shortcutId: String,
    intentUri: String = "",
  ): List<WidgetPanelPage> {
    val effective = WidgetPanelDefaults.effectivePages(pages).toMutableList()
    val index = pageIndex.coerceIn(0, effective.lastIndex)
    val page = effective[index]
    val updatedItems = page.items.filterNot {
      it.itemType == ITEM_TYPE_SHORTCUT &&
        it.packageName == packageName &&
        (it.shortcutId == shortcutId || (intentUri.isNotBlank() && it.intentUri == intentUri))
    }
    effective[index] = page.copy(items = updatedItems)
    return effective
  }

  fun removeWidgetFromPage(
    context: Context,
    pages: List<WidgetPanelPage>,
    pageIndex: Int,
    appWidgetId: Int,
  ): List<WidgetPanelPage> {
    val effective = WidgetPanelDefaults.effectivePages(pages).toMutableList()
    val index = pageIndex.coerceIn(0, effective.lastIndex)
    val page = effective[index]
    effective[index] = WidgetPanelGridLogic.removeItem(page, appWidgetId)
    if (appWidgetId > 0) {
      WidgetPopupHost.deleteAppWidgetId(context, appWidgetId)
    }
    return effective
  }

  fun replacePage(
    pages: List<WidgetPanelPage>,
    pageIndex: Int,
    page: WidgetPanelPage,
  ): List<WidgetPanelPage> {
    val effective = WidgetPanelDefaults.effectivePages(pages).toMutableList()
    val index = pageIndex.coerceIn(0, effective.lastIndex)
    effective[index] = page.copy(rowCount = maxOf(page.rowCount, WidgetPanelGridLogic.computeContentRowCount(page)))
    return effective
  }

  fun replaceItemOnPage(
    pages: List<WidgetPanelPage>,
    pageIndex: Int,
    item: WidgetPanelItem,
  ): List<WidgetPanelPage> {
    val effective = WidgetPanelDefaults.effectivePages(pages).toMutableList()
    val index = pageIndex.coerceIn(0, effective.lastIndex)
    effective[index] = WidgetPanelGridLogic.upsertItem(effective[index], item)
    return effective
  }

  fun updateItemOnPage(
    pages: List<WidgetPanelPage>,
    pageIndex: Int,
    item: WidgetPanelItem,
  ): List<WidgetPanelPage>? {
    val effective = WidgetPanelDefaults.effectivePages(pages).toMutableList()
    val index = pageIndex.coerceIn(0, effective.lastIndex)
    val page = effective[index]
    if (!WidgetPanelGridLogic.isAreaFree(
        page = page,
        x = item.x,
        y = item.y,
        spanX = item.spanX,
        spanY = item.spanY,
        ignoreWidgetId = item.appWidgetId,
        ignoreStackId = item.stackId.takeIf { it.isNotBlank() },
      )
    ) {
      return null
    }
    effective[index] = WidgetPanelGridLogic.upsertItem(page, item)
    return effective
  }
}
