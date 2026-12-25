package com.slideindex.app.todo

import android.content.Context
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureRuleCodec
import com.slideindex.app.settings.SettingsPreferencesEditor
import androidx.datastore.preferences.core.stringSetPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 兼容早期待办构建里使用过的动作编号。
 *
 * 早期分支把「快速记待办 / 待办识别 / 语音转待办」编码成 153/154/155，
 * 上游后续把这三个编号分配给了「快速分享 / 文本撤销 / 文本重做」。只在本机确实
 * 存在旧待办数据时做一次迁移，避免把普通用户的文本编辑动作误判成待办。
 */
@Singleton
class TodoLegacyActionMigration @Inject constructor(
    @ApplicationContext private val context: Context,
    private val editor: SettingsPreferencesEditor,
) {
    suspend fun run() {
        val flags = context.getSharedPreferences(FLAGS_NAME, Context.MODE_PRIVATE)
        if (flags.getBoolean(KEY_DONE, false)) return
        val todoPrefs = context.getSharedPreferences(TodoStore.PREFS_NAME, Context.MODE_PRIVATE)
        if (todoPrefs.all.isNotEmpty()) {
            val result = editor.edit { prefs ->
                listOf(
                    stringSetPreferencesKey("gesture_rules"),
                    stringSetPreferencesKey("gesture_rules_landscape"),
                ).forEach { key ->
                    val raw = prefs[key] ?: return@forEach
                    val rules = GestureRuleCodec.decodeAll(raw)
                    val migrated = rules.map { rule ->
                        when (rule.action) {
                            GestureAction.QuickShare -> rule.copy(action = GestureAction.QuickTodo)
                            GestureAction.TextUndo -> rule.copy(action = GestureAction.TodoRecognize)
                            GestureAction.TextRedo -> rule.copy(action = GestureAction.VoiceTodo)
                            else -> rule
                        }
                    }
                    prefs[key] = GestureRuleCodec.encodeAll(migrated)
                }
            }
            if (result.isFailure) return
        }
        flags.edit().putBoolean(KEY_DONE, true).apply()
    }

    private companion object {
        const val FLAGS_NAME = "todo_legacy_action_migration"
        const val KEY_DONE = "done"
    }
}
