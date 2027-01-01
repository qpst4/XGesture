package com.slideindex.app.ui.navigation

import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.platform.LocalContext
import com.slideindex.app.ai.AiModule
import com.slideindex.app.eta.ui.navigation.AppRoute
import com.slideindex.app.eta.ui.navigation.NewProviderType
import com.slideindex.app.eta.ui.screens.providers.CommunityCatalogProviderScreen
import com.slideindex.app.eta.ui.screens.providers.CommunityCatalogScreen
import com.slideindex.app.eta.ui.screens.providers.ModelProviderDetailScreen
import com.slideindex.app.eta.ui.screens.providers.ModelProviderListScreen
import com.slideindex.app.eta.ui.screens.providers.ProviderModelEditScreen
import com.slideindex.app.eta.ui.screens.terminal.LocalMagpieScreen
import com.slideindex.app.eta.ui.state.CommunityCatalogViewModel
import com.slideindex.app.ui.AiServiceHubScreen
import com.slideindex.app.ui.ai.AiServiceModelPickerScreen
import com.slideindex.app.ui.ai.AiServiceOcrRulesScreen
import com.slideindex.app.ui.ai.AiServiceRecognitionScreen
import com.slideindex.app.ui.ai.AiServiceSceneEditScreen
import com.slideindex.app.ui.ai.AiServiceScenesScreen
import top.yukonga.miuix.kmp.nav.core.NavEntryBuilder

fun NavEntryBuilder.aiServiceNavEntries(ctx: MainNavContext) {
    hiltEntry<AppNavKey.AiServiceHub> {
        AiServiceHubScreen(
            onBack = { ctx.navigateBack() },
            onOpenModels = { ctx.navigate(AppNavKey.AiServiceModels) },
            onOpenDefaultModel = { ctx.navigate(AppNavKey.AiServiceModelPicker()) },
            onOpenModuleModel = { module ->
                ctx.navigate(AppNavKey.AiServiceModelPicker(module.key))
            },
        )
    }
    hiltEntry<AppNavKey.AiServiceModelPicker> { key ->
        AiServiceModelPickerScreen(
            module = AiModule.fromKey(key.moduleKey),
            onBack = { ctx.navigateBack() },
        )
    }
    hiltEntry<AppNavKey.AiServiceModels> {
        ModelProviderListScreen(
            onNavigate = { route -> navigateProviderRoute(ctx, route) },
            onBack = { ctx.navigateBack() },
        )
    }
    hiltEntry<AppNavKey.AiServiceConnectionEdit> { key ->
        ModelProviderDetailScreen(
            providerId = key.connectionId,
            onNavigate = { route -> navigateProviderRoute(ctx, route) },
            onBack = { ctx.navigateBack() },
        )
    }
    hiltEntry<AppNavKey.AiProviderNew> { key ->
        val type = runCatching { NewProviderType.valueOf(key.newType) }
            .getOrDefault(NewProviderType.Custom)
        ModelProviderDetailScreen(
            newType = type,
            onNavigate = { route -> navigateProviderRoute(ctx, route) },
            onBack = { ctx.navigateBack() },
        )
    }
    hiltEntry<AppNavKey.AiProviderModelEdit> { key ->
        ProviderModelEditScreen(
            providerId = key.providerId,
            modelId = key.modelId,
            onBack = { ctx.navigateBack() },
        )
    }
    hiltEntry<AppNavKey.AiCommunityCatalog> {
        val store = viewModel<CommunityCatalogViewModel>().store
        CommunityCatalogScreen(
            store = store,
            onNavigate = { route -> navigateProviderRoute(ctx, route) },
            onBack = { ctx.navigateBack() },
        )
    }
    hiltEntry<AppNavKey.AiCommunityCatalogProvider> { key ->
        val store = viewModel<CommunityCatalogViewModel>().store
        CommunityCatalogProviderScreen(
            catalogId = key.catalogId,
            store = store,
            onImported = { providerId ->
                ctx.navigateBack()
                ctx.navigate(AppNavKey.AiServiceConnectionEdit(providerId))
            },
            onBack = { ctx.navigateBack() },
        )
    }
    hiltEntry<AppNavKey.AiMagpieGateway> {
        LocalMagpieScreen(
            context = LocalContext.current,
            onNavigate = { route -> navigateProviderRoute(ctx, route) },
            onBack = { ctx.navigateBack() },
        )
    }
    hiltEntry<AppNavKey.AiServiceRecognition> {
        AiServiceRecognitionScreen(
            onBack = { ctx.navigateBack() },
            onOpenModel = { ctx.navigate(AppNavKey.AiServiceModelPicker(AiModule.RECOGNITION.key)) },
            onOpenScenes = { ctx.navigate(AppNavKey.AiServiceScenes) },
            onSaveAsScene = { input, output ->
                ctx.navigate(
                    AppNavKey.AiServiceSceneEdit(
                        sceneId = null,
                        initialInput = input,
                        initialOutput = output,
                    ),
                )
            },
        )
    }
    hiltEntry<AppNavKey.AiServiceScenes> {
        AiServiceScenesScreen(
            onBack = { ctx.navigateBack() },
            onOpenScene = { sceneId -> ctx.navigate(AppNavKey.AiServiceSceneEdit(sceneId)) },
        )
    }
    hiltEntry<AppNavKey.AiServiceSceneEdit> { key ->
        AiServiceSceneEditScreen(
            sceneId = key.sceneId,
            initialInput = key.initialInput,
            initialOutput = key.initialOutput,
            onBack = { ctx.navigateBack() },
        )
    }
    hiltEntry<AppNavKey.AiServiceOcrRules> {
        AiServiceOcrRulesScreen(onBack = { ctx.navigateBack() })
    }
}

private fun navigateProviderRoute(ctx: MainNavContext, route: AppRoute) {
    when (route) {
        AppRoute.ModelProviders -> ctx.navigate(AppNavKey.AiServiceModels)
        is AppRoute.ModelProviderNew ->
            ctx.navigate(AppNavKey.AiProviderNew(route.providerType.name))
        is AppRoute.ModelProviderDetail ->
            ctx.navigate(AppNavKey.AiServiceConnectionEdit(route.providerId))
        is AppRoute.ModelEditor ->
            ctx.navigate(AppNavKey.AiProviderModelEdit(route.providerId, route.modelId))
        AppRoute.CommunityCatalog -> ctx.navigate(AppNavKey.AiCommunityCatalog)
        is AppRoute.CommunityCatalogProvider ->
            ctx.navigate(AppNavKey.AiCommunityCatalogProvider(route.catalogId))
        AppRoute.LocalMagpie -> ctx.navigate(AppNavKey.AiMagpieGateway)
    }
}
