package com.slideindex.app.notification

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 通知历史落盘层：原子写 + 损坏隔离。
 *
 * 回归目标（2026-12 审计）：`File.writeText` 先截断再写，进程写盘中途被杀会留下半截 JSON；
 * 旧实现把"解析失败"当成"没有历史"，下次合并落盘即以空为基准，**整份历史永久清零**。
 * 这里钉住三件事：写入不留半截、读取不把损坏当空、坏字节必须留档。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class NotificationHistoryStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun file(name: String = "notification_history.json"): File =
        File(tempFolder.newFolder(), name)

    private fun item(id: String, packageName: String = "com.example.app") = NotificationHistoryItem(
        id = id,
        packageName = packageName,
        title = "标题-$id",
        text = "正文-$id",
        postedAtMs = 1_700_000_000_000L,
        intentUri = null,
        notificationKey = "0|$packageName|$id",
    )

    private fun corruptSiblings(file: File): List<File> =
        file.parentFile?.listFiles()?.filter { it.name.contains(".corrupt-") }.orEmpty()

    @Test
    fun writeThenRead_roundTripsEveryItem() {
        val file = file()
        val store = NotificationHistoryStore(file)
        val items = listOf(item("a"), item("b", "com.example.other"))

        store.write(items)

        assertEquals(items, store.read())
    }

    @Test
    fun write_leavesNoTempFileBehind() {
        val file = file()
        val store = NotificationHistoryStore(file)

        store.write(listOf(item("a")))

        assertFalse("临时文件必须已 rename 掉", File(file.parentFile, "${file.name}.tmp").exists())
        assertTrue(file.exists())
    }

    @Test
    fun truncatedFile_isNotTreatedAsEmptyHistory_andIsQuarantined() {
        val file = file()
        val store = NotificationHistoryStore(file)
        val raw = NotificationHistoryCodec.encode(listOf(item("a"), item("b")))
        // 模拟"写盘写到一半被杀"：文件只剩前一半字节。
        file.writeText(raw.substring(0, raw.length / 2))

        val read = store.read()

        assertTrue("损坏文件不能被当成空历史后继续用", read.isEmpty())
        val quarantined = corruptSiblings(file)
        assertEquals("坏文件必须留档一份", 1, quarantined.size)
        assertEquals(
            "留档内容必须是原始坏字节（可人工恢复）",
            raw.substring(0, raw.length / 2),
            quarantined.single().readText(),
        )
        assertFalse("留档后正式文件应被移走，等待重写", file.exists())
    }

    @Test
    fun emptyJson_isNormalEmptyHistory_andIsNotQuarantined() {
        val file = file()
        val store = NotificationHistoryStore(file)
        file.writeText("[]")

        assertTrue(store.read().isEmpty())
        assertTrue("[] 是合法空历史，不该留档", corruptSiblings(file).isEmpty())
        assertTrue(file.exists())
    }

    @Test
    fun blankFile_isReadAsEmptyWithoutQuarantine() {
        val file = file()
        val store = NotificationHistoryStore(file)
        file.writeText("   \n")

        assertTrue(store.read().isEmpty())
        assertTrue(corruptSiblings(file).isEmpty())
    }

    @Test
    fun missingFile_readsAsEmpty() {
        val file = file()
        assertTrue(NotificationHistoryStore(file).read().isEmpty())
    }

    @Test
    fun secondWrite_fullyReplacesPreviousContent() {
        val file = file()
        val store = NotificationHistoryStore(file)
        store.write(listOf(item("a"), item("b")))
        store.write(listOf(item("c")))

        assertEquals(listOf(item("c")), store.read())
    }
}
