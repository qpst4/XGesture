package com.slideindex.app.ui.navigation

import com.slideindex.app.ui.ai.AiServiceConnectionEditScreen
import com.slideindex.app.ui.AiServiceHubScreen
import com.slideindex.app.ui.ai.AiServiceConnectionsScreen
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
            onOpenRecognition = { ctx.navigate(AppNavKey.AiServiceRecognition) },
            onOpenOcrRules = { ctx.navigate(AppNavKey.AiServiceOcrRules) },
        )
    }
    hiltEntry<AppNavKey.AiServiceModels> {
        AiServiceConnectionsScreen(
            onBack = { ctx.navigateBack() },
            onOpenConnection = { connectionId ->
                ctx.navigate(AppNavKey.AiServiceConnectionEdit(connectionId))
            },
        )
    }
    hiltEntry<AppNavKey.AiServiceConnectionEdit> { key ->
        AiServiceConnectionEditScreen(
            connectionId = key.connectionId,
            onBack = { ctx.navigateBack() },
        )
    }
    hiltEntry<AppNavKey.AiServiceRecognition> {
        AiServiceRecognitionScreen(
            onBack = { ctx.navigateBack() },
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
