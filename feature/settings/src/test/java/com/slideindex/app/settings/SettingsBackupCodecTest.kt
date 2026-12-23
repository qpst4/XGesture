package com.slideindex.app.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.slideindex.app.shell.ShellCommand
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class SettingsBackupCodecTest {
    private lateinit var repository: SettingsRepository

    @Before
    fun setUp() {
        runBlocking {
            val context = RuntimeEnvironment.getApplication()
            repository = testSettingsRepository(context)
            clearTestSettings(context)
            repository.setServiceEnabled(true)
            repository.setLeftEdgeEnabled(false)
            repository.setOnboardingCompleted(true)
        }
    }

    /**
     * `readSnapshot()` 读的是 `cacheScope` 里异步更新的缓存，写完立刻读会拿到旧值，
     * 因此这里等 flow 真正发射出期望的快照。
     */
    private suspend fun awaitSettings(predicate: (AppSettings) -> Boolean = { true }): AppSettings =
        withTimeout(5_000) { repository.settings.first(predicate) }

    @Test
    fun exportImport_roundTrip_restoresSettingsWithoutOnboardingFlag() = runBlocking {
        val outStream = ByteArrayOutputStream()
        repository.exportSettings("1.2.0", null, outStream).getOrThrow()

        repository.setServiceEnabled(false)
        repository.setLeftEdgeEnabled(true)
        repository.setOnboardingCompleted(false)

        val inStream = ByteArrayInputStream(outStream.toByteArray())
        val importedCount = repository.importSettings(inStream).getOrThrow().preferencesImported

        assertTrue(importedCount > 0)
        assertTrue(awaitSettings { it.serviceEnabled }.serviceEnabled)
        assertFalse(awaitSettings { !it.leftEdgeEnabled }.leftEdgeEnabled)
        assertFalse(awaitSettings { !it.onboardingCompleted }.onboardingCompleted)
    }

    @Test
    fun exportImport_roundTrip_preservesLongPreferences() = runBlocking {
        repository.setFaceDownHoldDurationMs(1_200L)
        repository.setFaceDownCooldownMs(4_000L)

        val outStream = ByteArrayOutputStream()
        repository.exportSettings("1.2.0", null, outStream).getOrThrow()

        repository.setFaceDownHoldDurationMs(800L)
        repository.setFaceDownCooldownMs(2_000L)

        val inStream = ByteArrayInputStream(outStream.toByteArray())
        repository.importSettings(inStream).getOrThrow()

        val restored = awaitSettings { it.faceDownGestureSettings.holdDurationMs == 1_200L }
        assertEquals(1_200L, restored.faceDownGestureSettings.holdDurationMs)
        assertEquals(4_000L, awaitSettings {
            it.faceDownGestureSettings.cooldownMs == 4_000L
        }.faceDownGestureSettings.cooldownMs)
    }

    @Test
    fun exportImport_includesSearchIconsDirectory() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val iconDir = File(context.filesDir, "search_icons").apply { mkdirs() }
        File(iconDir, "custom-test.png").writeBytes(byteArrayOf(1, 2, 3))

        val outStream = ByteArrayOutputStream()
        repository.exportSettings("1.2.0", null, outStream).getOrThrow()

        iconDir.deleteRecursively()

        val inStream = ByteArrayInputStream(outStream.toByteArray())
        repository.importSettings(inStream).getOrThrow()

        val restored = File(iconDir, "custom-test.png")
        assertTrue(restored.exists())
        assertEquals(3, restored.readBytes().size)
    }

    @Test
    fun exportImport_includesShellAndShortcutIconDirectories() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val shellDir = File(context.filesDir, "shell_icons").apply { mkdirs() }
        val shortcutDir = File(context.filesDir, "shortcut_icons").apply { mkdirs() }
        File(shellDir, "custom-shell.png").writeBytes(byteArrayOf(4, 5, 6))
        File(shortcutDir, "custom-shortcut.png").writeBytes(byteArrayOf(7, 8, 9))

        val outStream = ByteArrayOutputStream()
        repository.exportSettings("1.2.0", null, outStream).getOrThrow()

        shellDir.deleteRecursively()
        shortcutDir.deleteRecursively()

        val inStream = ByteArrayInputStream(outStream.toByteArray())
        repository.importSettings(inStream).getOrThrow()

        assertTrue(File(shellDir, "custom-shell.png").exists())
        assertTrue(File(shortcutDir, "custom-shortcut.png").exists())
    }

    @Test
    fun exportImport_includesShortcutImageCopiesDirectory() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val imageDir = File(context.filesDir, "shortcut_images").apply { mkdirs() }
        val image = File(imageDir, "stable-image.img").apply { writeBytes(byteArrayOf(10, 11, 12)) }

        val outStream = ByteArrayOutputStream()
        repository.exportSettings("1.2.0", null, outStream).getOrThrow()

        imageDir.deleteRecursively()

        val inStream = ByteArrayInputStream(outStream.toByteArray())
        repository.importSettings(inStream).getOrThrow()

        val restored = File(imageDir, "stable-image.img")
        assertTrue(restored.exists())
        assertTrue(restored.readBytes().contentEquals(byteArrayOf(10, 11, 12)))
    }

    @Test
    fun exportImport_preservesSearchPanelHistoryJson() = runBlocking {
        val historyJson = """[{"query":"test query","createdAtEpochMs":1234567890}]"""
        val sections = SensitiveBackupSections(searchPanelHistoryJson = historyJson)

        val outStream = ByteArrayOutputStream()
        repository.exportSettings("1.2.0", sections, outStream).getOrThrow()

        val inStream = ByteArrayInputStream(outStream.toByteArray())
        val result = repository.importSettings(inStream).getOrThrow()

        assertEquals(historyJson, result.sensitive.searchPanelHistoryJson)
    }

    @Test
    fun importSettings_rejectsUnsupportedFormat() = runBlocking {
        val invalid = """{"formatVersion":99,"exportedAtEpochMs":1,"appVersionName":"1.0","preferences":[]}"""
        val outStream = ByteArrayOutputStream()
        ZipOutputStream(outStream).use { zos ->
            zos.putNextEntry(ZipEntry("settings.json"))
            zos.write(invalid.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        val inStream = ByteArrayInputStream(outStream.toByteArray())

        val result = repository.importSettings(inStream)

        assertTrue(result.isFailure)
    }

    @Test
    fun importSettings_acceptsLegacySearchEngineIconsPath() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val outStream = ByteArrayOutputStream()
        ZipOutputStream(outStream).use { zos ->
            zos.putNextEntry(ZipEntry("settings.json"))
            zos.write(
                """
                {
                  "formatVersion": 2,
                  "exportedAtEpochMs": 1,
                  "appVersionName": "1.0",
                  "preferences": [
                    {"key":"service_enabled","type":"boolean","value":"true"}
                  ]
                }
                """.trimIndent().toByteArray(Charsets.UTF_8),
            )
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("search_engine_icons/legacy.png"))
            zos.write(byteArrayOf(9, 8, 7))
            zos.closeEntry()
        }

        val inStream = ByteArrayInputStream(outStream.toByteArray())
        repository.importSettings(inStream).getOrThrow()

        val restored = File(context.filesDir, "search_icons/legacy.png")
        assertTrue(restored.exists())
        assertEquals(3, restored.readBytes().size)
    }

    /**
     * 选择性导入的回归网：只导入 Shell 模块，未选中的模块必须保持导入前的本地值。
     * 这直接对应「清数据后只恢复健康模块，别把出 bug 的模块带回来」这条诉求。
     */
    @Test
    fun importWithModules_onlyTouchesSelectedModules() = runBlocking {
        repository.setShellCommands(listOf(ShellCommand(label = "backup", command = "echo backup")))
        repository.setLeftEdgeEnabled(true)
        awaitSettings { it.shellCommands.singleOrNull()?.label == "backup" && it.leftEdgeEnabled }

        val outStream = ByteArrayOutputStream()
        repository.exportSettings("1.2.0", null, outStream).getOrThrow()

        repository.setShellCommands(listOf(ShellCommand(label = "local", command = "echo local")))
        repository.setLeftEdgeEnabled(false)
        awaitSettings { it.shellCommands.singleOrNull()?.label == "local" && !it.leftEdgeEnabled }

        val result = repository.importSettings(
            ByteArrayInputStream(outStream.toByteArray()),
            modules = setOf(SettingsModule.SHELL),
        ).getOrThrow()

        assertEquals(1, result.preferencesImported)
        val restored = awaitSettings { it.shellCommands.singleOrNull()?.label == "backup" }
        assertEquals("echo backup", restored.shellCommands.single().command)
        // 未选中的「边缘手势」模块保持本地值 false，不能被备份里的 true 覆盖。
        assertFalse(restored.leftEdgeEnabled)
    }

    @Test
    fun exportImport_roundTrip_preservesExternalStores() = runBlocking {
        val external = mapOf(
            SettingsBackupExternalStore.MACRO.id to """{"macros_v2_json":"[]"}""",
            SettingsBackupExternalStore.STASH_META.id to """{"version":1}""",
        )
        val outStream = ByteArrayOutputStream()
        repository.exportSettings(
            "1.2.0",
            SensitiveBackupSections(externalStores = external),
            outStream,
        ).getOrThrow()

        val result = repository.importSettings(
            ByteArrayInputStream(outStream.toByteArray()),
        ).getOrThrow()

        assertEquals(external, result.sensitive.externalStores)
    }

    // ---- schema 版本不是用户数据：不许跟着备份走 ----

    @Test
    fun export_skipsSettingsSchemaVersion() {
        val prefs = mutablePreferencesOf(
            SettingsPreferenceKeys.SETTINGS_SCHEMA_VERSION to 2,
            SettingsPreferenceKeys.CLIPBOARD_FLOAT_SHOW_CHIP to true,
        )

        val json = SettingsBackupCodec.encode(prefs, "1.2.3")

        assertFalse(
            "schema 版本不该进备份：还原旧备份会把版本回滚、下次启动重放全部迁移",
            json.contains(SettingsPreferenceKeys.SETTINGS_SCHEMA_VERSION.name),
        )
        assertTrue("普通设置仍要照常导出", json.contains(SettingsPreferenceKeys.CLIPBOARD_FLOAT_SHOW_CHIP.name))
    }

    @Test
    fun export_skipsLegacyClipboardFloatMasterSwitch() {
        val prefs = mutablePreferencesOf(
            SettingsPreferenceKeys.LEGACY_CLIPBOARD_FLOAT_ENABLED to false,
            SettingsPreferenceKeys.CLIPBOARD_IME_AUTO_SHOW to true,
        )

        val json = SettingsBackupCodec.encode(prefs, "1.2.3")

        assertFalse(
            "已废弃的浮动剪贴板总开关不该继续被备份搬运",
            json.contains(SettingsPreferenceKeys.LEGACY_CLIPBOARD_FLOAT_ENABLED.name),
        )
        assertTrue(json.contains(SettingsPreferenceKeys.CLIPBOARD_IME_AUTO_SHOW.name))
    }

    @Test
    fun import_legacyClipboardFloatOffAlsoDisablesImeAutoShow() {
        val prefs = mutablePreferencesOf(
            SettingsPreferenceKeys.CLIPBOARD_IME_AUTO_SHOW to true,
        )
        val legacyDocument = SettingsBackupDocument(
            formatVersion = 1,
            exportedAtEpochMs = 0L,
            appVersionName = "1.10.0",
            preferences = listOf(
                SettingsPreferenceEntry(
                    key = SettingsPreferenceKeys.LEGACY_CLIPBOARD_FLOAT_ENABLED.name,
                    type = "boolean",
                    value = "false",
                ),
            ),
        )

        SettingsBackupCodec.apply(legacyDocument, prefs)

        assertFalse(
            "旧备份关过总开关，导入后不能再自动弹出键盘小窗",
            prefs[SettingsPreferenceKeys.CLIPBOARD_IME_AUTO_SHOW] ?: true,
        )
        assertNull(
            "旧总开关键只做迁移读取，不能写进新数据",
            prefs[SettingsPreferenceKeys.LEGACY_CLIPBOARD_FLOAT_ENABLED],
        )
    }

    @Test
    fun import_neverRollsBackSettingsSchemaVersion() {
        // 旧备份文件里仍然带着 schema 版本（当时还没有这条排除规则）。
        val prefs = mutablePreferencesOf(SettingsPreferenceKeys.SETTINGS_SCHEMA_VERSION to 2)
        val legacyDocument = SettingsBackupDocument(
            formatVersion = 1,
            exportedAtEpochMs = 0L,
            appVersionName = "1.10.0",
            preferences = listOf(
                SettingsPreferenceEntry(
                    key = SettingsPreferenceKeys.SETTINGS_SCHEMA_VERSION.name,
                    type = "int",
                    value = "0",
                ),
            ),
        )

        SettingsBackupCodec.apply(legacyDocument, prefs)

        assertEquals(
            "导入必须忽略备份里的 schema 版本，否则迁移会重放",
            2,
            prefs[SettingsPreferenceKeys.SETTINGS_SCHEMA_VERSION],
        )
    }

    // ---- 快捷方式角标由「隐藏」反转为「显示」：旧备份导入时也要取反 ----

    private val legacyHideShortcutBadge = booleanPreferencesKey("hide_shortcut_badge")

    @Test
    fun export_skipsLegacyHideShortcutBadgeKey() {
        val prefs = mutablePreferencesOf(
            legacyHideShortcutBadge to true,
            SettingsPreferenceKeys.SHOW_SHORTCUT_BADGE to false,
        )

        val json = SettingsBackupCodec.encode(prefs, "1.2.3")

        assertFalse(json.contains(legacyHideShortcutBadge.name))
        assertTrue(json.contains(SettingsPreferenceKeys.SHOW_SHORTCUT_BADGE.name))
    }

    @Test
    fun import_legacyHiddenShortcutBadgeInvertsIntoShowShortcutBadge() {
        val prefs = mutablePreferencesOf()
        val legacyDocument = SettingsBackupDocument(
            formatVersion = 1,
            exportedAtEpochMs = 0L,
            appVersionName = "1.99.0",
            preferences = listOf(
                SettingsPreferenceEntry(
                    key = legacyHideShortcutBadge.name,
                    type = "boolean",
                    value = "true",
                ),
            ),
        )

        SettingsBackupCodec.apply(legacyDocument, prefs)

        assertEquals(false, prefs[SettingsPreferenceKeys.SHOW_SHORTCUT_BADGE])
        assertNull(prefs.asMap()[legacyHideShortcutBadge])
    }

    @Test
    fun import_newShowShortcutBadgeWinsOverLegacyKey() {
        val prefs = mutablePreferencesOf()
        val document = SettingsBackupDocument(
            formatVersion = 3,
            exportedAtEpochMs = 0L,
            appVersionName = "1.100.0",
            preferences = listOf(
                SettingsPreferenceEntry(
                    key = legacyHideShortcutBadge.name,
                    type = "boolean",
                    value = "false",
                ),
                SettingsPreferenceEntry(
                    key = SettingsPreferenceKeys.SHOW_SHORTCUT_BADGE.name,
                    type = "boolean",
                    value = "false",
                ),
            ),
        )

        SettingsBackupCodec.apply(document, prefs)

        assertEquals(false, prefs[SettingsPreferenceKeys.SHOW_SHORTCUT_BADGE])
        assertNull(prefs.asMap()[legacyHideShortcutBadge])
    }

    // ---- 手写 JSON 分区：编解码 round-trip（不是整份 prefs 拷贝，字段漏了没人报错） ----

    @Test
    fun exportImport_roundTrip_preservesMultiTouchGestureSection() = runBlocking {
        val gestureJson =
            """{"enabled":true,"keyboardBehavior":"above","entries":[{"id":"g1","name":"捏合"}]}"""
        val outStream = ByteArrayOutputStream()
        repository.exportSettings(
            "1.2.0",
            SensitiveBackupSections(multiTouchGestureJson = gestureJson),
            outStream,
        ).getOrThrow()

        val result = repository.importSettings(
            ByteArrayInputStream(outStream.toByteArray()),
        ).getOrThrow()

        assertEquals(
            "多指手势分区必须原样回来；它不在主 DataStore 里，漏了不会被任何穷举守卫发现",
            gestureJson,
            result.sensitive.multiTouchGestureJson,
        )
    }

    @Test
    fun exportWithModuleFilter_dropsUnselectedMultiTouchSection() = runBlocking {
        // 只备份 Shell：先放一条 Shell 设置，否则导出会得到一份"什么都没有"的包，
        // 导入时的 validate 会直接拒绝（那是另一条规则，不要混进本用例）。
        repository.setShellCommands(listOf(ShellCommand(label = "backup", command = "echo backup")))
        awaitSettings { it.shellCommands.singleOrNull()?.label == "backup" }

        val outStream = ByteArrayOutputStream()
        repository.exportSettings(
            "1.2.0",
            SensitiveBackupSections(multiTouchGestureJson = """{"enabled":true}"""),
            outStream,
            modules = setOf(SettingsModule.SHELL),
        ).getOrThrow()

        val result = repository.importSettings(
            ByteArrayInputStream(outStream.toByteArray()),
        ).getOrThrow()

        // 只备份 Shell 时不能把手势分区一起带走，否则"选择性恢复"会改掉用户没选中的模块。
        assertNull(result.sensitive.multiTouchGestureJson)
    }

    @Test
    fun decode_legacyDocumentWithoutMultiTouchSectionYieldsNull() {
        val legacy = """
            {"formatVersion":1,"exportedAtEpochMs":0,"appVersionName":"1.10.0","preferences":[]}
        """.trimIndent()

        val document = SettingsBackupCodec.decode(legacy)

        // 旧备份没有这个字段，解码不能失败，也不能被当成"空字符串分区"去覆盖本地。
        assertNull(document.multiTouchGestureJson)
        assertEquals(1, document.formatVersion)
    }
}

private suspend fun clearTestSettings(context: Context) {
    val editor = SettingsPreferencesEditor(context)
    editor.edit { prefs ->
        prefs.asMap().keys.toList().forEach { key -> prefs.remove(key) }
    }
}
