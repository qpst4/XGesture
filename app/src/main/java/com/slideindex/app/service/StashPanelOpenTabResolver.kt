package com.slideindex.app.service

import com.slideindex.app.overlay.StashPanelInitialTab
import com.slideindex.app.overlay.history.HistoryPanelTab
import com.slideindex.app.overlay.history.StashPanelTabMemory
import com.slideindex.app.settings.StashPanelHandleOpenTab

/**
 * 「侧边面板」动作与贴边把手共用的初始页签判定。
 *
 * 设置见 [StashPanelHandleOpenTab]：默认 CLIPBOARD 是加这条设置之前的历史行为；
 * “记住上次页签”读进程级的 [StashPanelTabMemory]（面板每次换页都会写它）。
 */
internal fun resolveStashPanelInitialTab(openTab: StashPanelHandleOpenTab): StashPanelInitialTab =
    when (openTab) {
        StashPanelHandleOpenTab.STASH -> StashPanelInitialTab.Stash
        StashPanelHandleOpenTab.CLIPBOARD -> StashPanelInitialTab.Clipboard
        StashPanelHandleOpenTab.REMEMBER_LAST -> when (StashPanelTabMemory.tab) {
            HistoryPanelTab.Stash -> StashPanelInitialTab.Stash
            HistoryPanelTab.Clipboard -> StashPanelInitialTab.Clipboard
        }
    }
