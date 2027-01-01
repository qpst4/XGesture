package com.slideindex.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.slideindex.app.eta.agent.model.AgentMessage
import com.slideindex.app.eta.agent.model.AgentUserContentPart
import com.slideindex.app.eta.agent.model.AgentUserTurnOrigin
import com.slideindex.app.eta.agent.model.provider.AgentModelClient
import com.slideindex.app.eta.agent.model.provider.AssistantBlockKind
import com.slideindex.app.eta.agent.model.provider.ProviderClientFactory
import com.slideindex.app.eta.agent.model.provider.ProviderEvent
import com.slideindex.app.eta.agent.model.provider.ProviderRequest
import com.slideindex.app.eta.agent.model.provider.ProviderRequestPurpose
import com.slideindex.app.eta.agent.runtime.AgentRunCancelledException
import com.slideindex.app.eta.agent.runtime.AgentRunController
import com.slideindex.app.eta.data.model.Model
import com.slideindex.app.eta.data.model.ProviderSetting
import com.slideindex.app.eta.data.repository.ProviderRepository
import com.slideindex.app.eta.data.repository.RuntimeConfigRepository
import java.io.ByteArrayOutputStream
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface AiServiceResult<out T> {
    data class Success<T>(val value: T) : AiServiceResult<T>
    data class Failure(val message: String) : AiServiceResult<Nothing>
}

internal enum class AiModuleUnavailableReason {
    NOT_CONFIGURED,
    PROVIDER_DISABLED,
    MODEL_DISABLED,
    VISION_REQUIRED,
}

internal data class AiModuleResolution(
    val followsDefault: Boolean,
    val provider: ProviderSetting?,
    val model: Model?,
    val credentialsReady: Boolean,
    val config: AgentModelClient.ModelConfig?,
    val reason: AiModuleUnavailableReason?,
) {
    val isReady: Boolean
        get() = reason == null && config != null && credentialsReady
}

/**
 * 本应用的 AI 识别 / 注入文本 / 云端翻译 / 云端 OCR 与 Eta Provider 协议层之间的唯一桥接。
 * 模型选择与协议请求全部走 Eta 移植过来的 RuntimeConfigRepository / ProviderClientFactory，
 * 本对象只负责把“识别场景 + 输入”组装成 AgentMessage 并消费流式事件。
 */
internal object AiModelGateway {
    /** 当前全局选中的 Provider / Model（与 Eta 模型提供商页的勾选一致）。 */
    suspend fun currentConfig(): AgentModelClient.ModelConfig? =
        RuntimeConfigRepository.currentRuntimeConfig()

    /**
     * 解析模块实际使用的模型。显式绑定失效时返回不可用原因，不静默切换到别的模型；
     * 未做显式绑定时才跟随模型提供商页面里的默认 Provider / Model。
     */
    suspend fun resolveModule(module: AiModule): AiModuleResolution {
        ProviderRepository.ensureBuiltInsMerged()
        val settings = ProviderRepository.repairSelection()
        val selection = RuntimeConfigRepository.moduleSelection(module.key)
        val followsDefault = selection == null
        val providerId = selection?.providerId ?: settings.selectedProviderId
        val modelId = selection?.modelId ?: settings.selectedModelId
        val provider = providerId?.let { ProviderRepository.providerById(it) }
        val model = provider?.models?.firstOrNull { it.id == modelId }

        val reason = when {
            provider == null || model == null -> AiModuleUnavailableReason.NOT_CONFIGURED
            !provider.isEnabled -> AiModuleUnavailableReason.PROVIDER_DISABLED
            !model.isEnabled -> AiModuleUnavailableReason.MODEL_DISABLED
            module.requiresVision && model.isKnownTextOnly -> AiModuleUnavailableReason.VISION_REQUIRED
            else -> null
        }
        val config = if (reason == null) {
            RuntimeConfigRepository.buildRuntimeConfig(provider!!, model!!)
        } else {
            null
        }
        return AiModuleResolution(
            followsDefault = followsDefault,
            provider = provider,
            model = model,
            credentialsReady = AiProviderStatus.isReady(provider),
            config = config,
            reason = reason,
        )
    }

    suspend fun configFor(module: AiModule): AgentModelClient.ModelConfig? =
        resolveModule(module).takeIf { it.isReady }?.config

    fun unavailableMessage(resolution: AiModuleResolution): String = when (resolution.reason) {
        AiModuleUnavailableReason.NOT_CONFIGURED ->
            "请先在模型提供商中配置并选择可用模型" // i18n-ignore
        AiModuleUnavailableReason.PROVIDER_DISABLED ->
            "所选模型提供商已停用或不存在，请重新选择模型" // i18n-ignore
        AiModuleUnavailableReason.MODEL_DISABLED ->
            "所选模型已停用或不存在，请重新选择模型" // i18n-ignore
        AiModuleUnavailableReason.VISION_REQUIRED ->
            "该功能需要支持图片输入的模型，请重新选择" // i18n-ignore
        null -> if (!resolution.credentialsReady) {
            "所选模型提供商尚未配置可用凭据" // i18n-ignore
        } else {
            "模型不可用" // i18n-ignore
        }
    }

    suspend fun configFor(providerId: String?, modelId: String?): AgentModelClient.ModelConfig? {
        if (providerId.isNullOrBlank()) return currentConfig()
        val provider = com.slideindex.app.eta.data.repository.ProviderRepository.providerById(providerId)
            ?: return null
        val model = provider.models.firstOrNull { it.id == modelId && it.isEnabled }
            ?: provider.models.filter { it.isEnabled }.minByOrNull { it.sortOrder }
            ?: return null
        return RuntimeConfigRepository.buildRuntimeConfig(provider, model)
    }

    suspend fun recognizeStream(
        scenes: List<AiScene>,
        input: String,
        imageDataUrl: String?,
        onDelta: suspend (String) -> Unit,
        config: AgentModelClient.ModelConfig? = null,
    ): AiServiceResult<String> {
        val resolved = config ?: configFor(AiModule.RECOGNITION)
            ?: return AiServiceResult.Failure("请先在模型提供商中配置并选择可用模型") // i18n-ignore
        if (scenes.isEmpty()) return AiServiceResult.Failure("没有启用的识别场景") // i18n-ignore
        return completeText(
            config = resolved,
            systemPrompt = buildCombinedPrompt(scenes),
            userText = inputWithTimeContext(input),
            imageDataUrl = imageDataUrl,
            onDelta = onDelta,
        )
    }

    suspend fun recognize(
        scenes: List<AiScene>,
        input: String,
        imageDataUrl: String?,
        config: AgentModelClient.ModelConfig? = null,
    ): AiServiceResult<String> = recognizeStream(
        scenes = scenes,
        input = input,
        imageDataUrl = imageDataUrl,
        onDelta = {},
        config = config,
    )

    suspend fun recognizeScene(
        scene: AiScene,
        input: String,
        imageDataUrl: String?,
        config: AgentModelClient.ModelConfig? = null,
    ): AiServiceResult<String> {
        val resolved = config ?: configFor(AiModule.RECOGNITION)
            ?: return AiServiceResult.Failure("请先在模型提供商中配置并选择可用模型") // i18n-ignore
        val systemPrompt = buildString {
            append(scene.promptFragment.trim())
            val typeNames = scene.types.joinToString("、") { it.id } // i18n-ignore
            if (typeNames.isNotBlank()) {
                append("\n\n类型名称：").append(typeNames.trim()) // i18n-ignore
            }
            appendTimeRule(this, scene)
            append("\n\n请只返回 JSON 数组，不要输出 Markdown 代码块或解释。") // i18n-ignore
        }
        return completeText(
            config = resolved,
            systemPrompt = systemPrompt,
            userText = inputWithTimeContext(input),
            imageDataUrl = imageDataUrl,
            onDelta = {},
        )
    }

    suspend fun chatText(
        prompt: String,
        config: AgentModelClient.ModelConfig? = null,
    ): AiServiceResult<String> {
        val resolved = config ?: configFor(AiModule.INJECT_TEXT)
            ?: return AiServiceResult.Failure("请先在模型提供商中配置并选择可用模型") // i18n-ignore
        return completeText(
            config = resolved,
            systemPrompt = "",
            userText = prompt,
            imageDataUrl = null,
            onDelta = {},
        )
    }

    suspend fun chatTextStream(
        prompt: String,
        onDelta: suspend (String) -> Unit,
        config: AgentModelClient.ModelConfig? = null,
    ): AiServiceResult<String> {
        val resolved = config ?: configFor(AiModule.INJECT_TEXT)
            ?: return AiServiceResult.Failure("请先在模型提供商中配置并选择可用模型") // i18n-ignore
        return completeText(
            config = resolved,
            systemPrompt = "",
            userText = prompt,
            imageDataUrl = null,
            onDelta = onDelta,
        )
    }

    suspend fun completeText(
        config: AgentModelClient.ModelConfig,
        systemPrompt: String,
        userText: String,
        imageDataUrl: String?,
        onDelta: suspend (String) -> Unit,
        includeProviderPrompt: Boolean = true,
    ): AiServiceResult<String> {
        val system = buildString {
            val providerPrompt = if (includeProviderPrompt) config.systemPrompt.trim() else ""
            if (providerPrompt.isNotEmpty()) append(providerPrompt)
            if (systemPrompt.isNotBlank()) {
                if (isNotEmpty()) append("\n\n")
                append(systemPrompt)
            }
        }
        val userParts = buildList {
            if (userText.isNotEmpty()) add(AgentUserContentPart.Text(userText))
            if (!imageDataUrl.isNullOrBlank()) {
                add(AgentUserContentPart.Image(reference = imageDataUrl, mimeType = "image/jpeg"))
            }
        }
        if (userParts.isEmpty()) return AiServiceResult.Failure("没有可发送的输入内容") // i18n-ignore
        val messages = buildList {
            if (system.isNotBlank()) add(AgentMessage.system(system))
            add(
                AgentMessage.User(
                    parts = userParts,
                    origin = AgentUserTurnOrigin.PROMPT,
                    structuredContent = userParts.size != 1 || userParts.first() !is AgentUserContentPart.Text,
                ),
            )
        }
        val request = ProviderRequest(
            config = config,
            messages = messages,
            tools = emptyList(),
            purpose = ProviderRequestPurpose.CHAT,
        )
        val controller = AgentRunController()
        val job = currentCoroutineContext().job
        val cancellation = job.invokeOnCompletion { cause -> if (cause != null) controller.cancel() }
        try {
            return coroutineScope {
                val events = Channel<ProviderEvent>(Channel.UNLIMITED)
                val emitted = AtomicBoolean(false)
                val consumer = launch {
                    for (event in events) {
                        if (event is ProviderEvent.BlockDelta &&
                            event.kind == AssistantBlockKind.TEXT &&
                            event.delta.isNotEmpty()
                        ) {
                            emitted.set(true)
                            onDelta(event.delta)
                        }
                    }
                }
                val response = try {
                    withContext(Dispatchers.IO) {
                        ProviderClientFactory.getClient(config).complete(request, controller) { event ->
                            events.trySend(event)
                        }
                    }
                } finally {
                    events.close()
                }
                consumer.join()
                val content = response.assistantMessage.textContent
                if (!emitted.get() && content.isNotEmpty()) onDelta(content)
                if (content.isBlank()) {
                    AiServiceResult.Failure("返回内容为空") // i18n-ignore
                } else {
                    AiServiceResult.Success(content)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: AgentRunCancelledException) {
            return AiServiceResult.Failure("已取消") // i18n-ignore
        } catch (error: Exception) {
            return AiServiceResult.Failure(error.message ?: error.javaClass.simpleName)
        } finally {
            cancellation.dispose()
        }
    }

    /** 云端 OCR / 翻译模块的统一文本补全入口；模块提示词由调用方按各自语义组装。 */
    suspend fun completeForModule(
        module: AiModule,
        systemPrompt: String,
        userText: String,
        imageDataUrl: String? = null,
        onDelta: suspend (String) -> Unit = {},
    ): AiServiceResult<String> {
        val resolution = resolveModule(module)
        val config = resolution.takeIf { it.isReady }?.config
            ?: return AiServiceResult.Failure(unavailableMessage(resolution))
        return completeText(
            config = config,
            systemPrompt = systemPrompt,
            userText = userText,
            imageDataUrl = imageDataUrl,
            onDelta = onDelta,
            includeProviderPrompt = false,
        )
    }

    fun imageDataUrl(context: Context, uri: Uri): String? {
        return runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return null
            val source = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val maxSide = 1600
            val scale = minOf(1f, maxSide.toFloat() / maxOf(source.width, source.height).coerceAtLeast(1))
            val bitmap = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    source,
                    (source.width * scale).toInt().coerceAtLeast(1),
                    (source.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                source
            }
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            if (bitmap !== source) bitmap.recycle()
            source.recycle()
            "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }

    private fun inputWithTimeContext(input: String): String {
        val now = ZonedDateTime.now()
        val time = now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss XXX"))
        return "当前时间：$time\n时区：${ZoneId.systemDefault().id}\n\n$input" // i18n-ignore
    }

    private fun appendTimeRule(builder: StringBuilder, scene: AiScene) {
        val lead = scene.leadMinutes.coerceAtLeast(0)
        when (scene.timeRule) {
            AiTimeRule.LEAD -> builder.append(
                "\n时间规则：事件提前提醒（提前 $lead 分钟）。" + // i18n-ignore
                    "eventAt 写事件实际发生时间；remindAt 写 eventAt 减去 $lead 分钟后的提醒时间。" + // i18n-ignore
                    "无法确定 eventAt 时 remindAt 填 null。", // i18n-ignore
            ) // i18n-ignore
            AiTimeRule.DIRECT -> builder.append(
                "\n时间规则：直接提醒。eventAt 写事件发生时间，remindAt 与 eventAt 相同，不要提前。", // i18n-ignore
            ) // i18n-ignore
            AiTimeRule.NONE -> builder.append(
                "\n时间规则：不生成提醒。eventAt 可以为空，remindAt 一律填 null。", // i18n-ignore
            ) // i18n-ignore
        }
    }

    private fun buildCombinedPrompt(scenes: List<AiScene>): String = buildString {
        append("请根据以下识别场景对输入内容进行结构化提取，只返回 JSON 数组，不要输出 Markdown 代码块或解释。\n") // i18n-ignore
        scenes.forEach { scene ->
            append("\n【").append(scene.name).append("】\n") // i18n-ignore
            append(scene.promptFragment.trim())
            val typeNames = scene.types.joinToString("、") { it.id } // i18n-ignore
            if (typeNames.isNotBlank()) {
                append("\n类型名称：").append(typeNames.trim()) // i18n-ignore
            }
            appendTimeRule(this, scene)
        }
        append("\n\n每个结果必须包含 title 和 type；不要编造输入中不存在的信息。") // i18n-ignore
    }
}
