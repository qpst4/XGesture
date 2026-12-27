package com.slideindex.app.ui.viewmodel

import android.content.Context
import androidx.lifecycle.viewModelScope
import com.slideindex.app.R
import com.slideindex.app.cloudbackup.CloudBackupCoordinator
import com.slideindex.app.cloudstorage.CloudStorageConfig
import com.slideindex.app.cloudstorage.CloudStorageSettings
import com.slideindex.app.diagnostic.CloudStorageTrace
import com.slideindex.app.settings.CloudStorageConfigRepository
import com.slideindex.app.settings.SettingsRepository
import com.slideindex.app.ui.feedback.UserMessageBus
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 连接测试的界面状态；[success] 为 null 表示还没有测过。 */
data class CloudConnectionTestState(
    val testing: Boolean = false,
    val success: Boolean? = null,
    val message: String? = null,
)

@HiltViewModel
class CloudStorageSettingsViewModel @Inject constructor(
    private val configRepository: CloudStorageConfigRepository,
    private val coordinator: CloudBackupCoordinator,
    settingsRepository: SettingsRepository,
    userMessageBus: UserMessageBus,
    @ApplicationContext context: Context,
) : SettingsViewModel(settingsRepository, userMessageBus, context) {

    val cloudSettings: StateFlow<CloudStorageSettings> = configRepository.settings
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = CloudStorageSettings.EMPTY,
        )

    private val _connectionTest = MutableStateFlow(CloudConnectionTestState())
    val connectionTest: StateFlow<CloudConnectionTestState> = _connectionTest.asStateFlow()

    fun testConnection(config: CloudStorageConfig) {
        if (_connectionTest.value.testing) return
        viewModelScope.launch {
            _connectionTest.value = CloudConnectionTestState(testing = true)
            _connectionTest.value = runCatching { coordinator.testConnection(config) }.fold(
                onSuccess = {
                    CloudConnectionTestState(
                        success = true,
                        message = appContext.getString(R.string.cloud_storage_connection_ok),
                    )
                },
                onFailure = { error ->
                    CloudConnectionTestState(
                        success = false,
                        message = error.message ?: error::class.simpleName,
                    )
                },
            )
        }
    }

    fun dismissConnectionTest() {
        _connectionTest.value = CloudConnectionTestState()
    }

    /** 目录选择器用；调用方在 IO 里跑，失败通过 Result 带回界面。 */
    suspend fun listDirectories(
        config: CloudStorageConfig,
        path: String,
    ): Result<List<String>> = runCatching { coordinator.listDirectories(config, path) }

    suspend fun createDirectory(
        config: CloudStorageConfig,
        path: String,
    ): Result<Unit> = runCatching { coordinator.createDirectory(config, path) }

    /** 保存（并在需要时切换当前）成功后才回调，避免写入未完成就返回上一页。 */
    fun saveConfig(
        config: CloudStorageConfig,
        makeActive: Boolean,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            CloudStorageTrace.record(
                appContext,
                "ui saveConfig id=${config.id} type=${config.javaClass.simpleName} makeActive=$makeActive",
            )
            configRepository.saveAndSetActive(config, makeActive)
                .onSuccess {
                    CloudStorageTrace.record(appContext, "ui saveConfig id=${config.id} OK")
                    onSuccess()
                }
                .onFailure { error ->
                    CloudStorageTrace.record(
                        appContext,
                        "ui saveConfig id=${config.id} FAILED ${CloudStorageTrace.brief(error)}",
                    )
                    if (error !is kotlinx.coroutines.CancellationException) {
                        userMessageBus.showError(appContext.getString(R.string.settings_save_failed))
                    }
                }
        }
    }

    fun removeConfig(configId: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            CloudStorageTrace.record(appContext, "ui removeConfig id=$configId requested")
            configRepository.remove(configId)
                .onSuccess {
                    CloudStorageTrace.record(appContext, "ui removeConfig id=$configId OK")
                    onSuccess()
                }
                .onFailure { error ->
                    CloudStorageTrace.record(
                        appContext,
                        "ui removeConfig id=$configId FAILED ${CloudStorageTrace.brief(error)}",
                    )
                    if (error !is kotlinx.coroutines.CancellationException) {
                        userMessageBus.showError(appContext.getString(R.string.settings_save_failed))
                    }
                }
        }
    }

    fun setRetentionCount(count: Int) = launchSettingsWrite {
        configRepository.setRetentionCount(count)
    }
}
