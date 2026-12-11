package com.slideindex.app.ui.navigation

import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.yukonga.miuix.kmp.nav.core.NavEntryBuilder
import com.slideindex.app.ui.WidgetPanelSettingsScreen
import com.slideindex.app.ui.viewmodel.WidgetPanelEditorViewModel
import com.slideindex.app.ui.widgetpanel.WidgetPanelListScreen
import com.slideindex.app.widget.WidgetPanelMutator

fun NavEntryBuilder.widgetPanelNavEntries(ctx: MainNavContext) {
    hiltEntry<AppNavKey.WidgetPanel> {
        val viewModel: WidgetPanelEditorViewModel = hiltViewModel()
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        WidgetPanelListScreen(
            pages = uiState.pages,
            onBack = { ctx.navigateBackTo(AppNavKey.ExtensionHub) },
            onCreate = {
                val added = WidgetPanelMutator.addPage(uiState.pages)
                viewModel.setPages(added)
                added.lastOrNull()?.let { page ->
                    ctx.navigate(AppNavKey.WidgetPanelEdit(page.id))
                }
            },
            onOpen = { pageId -> ctx.navigate(AppNavKey.WidgetPanelEdit(pageId)) },
            onReorder = { pages -> viewModel.setPages(pages) },
            onDelete = { pageId ->
                val index = uiState.pages.indexOfFirst { it.id == pageId }
                if (index >= 0) {
                    WidgetPanelMutator.removePage(uiState.pages, index)?.let { viewModel.setPages(it) }
                }
            },
        )
    }

    hiltEntry<AppNavKey.WidgetPanelEdit> { key ->
        val viewModel: WidgetPanelEditorViewModel = hiltViewModel()
        WidgetPanelSettingsScreen(
            viewModel = viewModel,
            onBack = { ctx.navigateBackTo(AppNavKey.WidgetPanel) },
            onPreviewWidget = { ctx.showWidgetPanelPreview() },
            initialPageId = key.pageId,
        )
    }
}
