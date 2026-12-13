package com.slideindex.app.ui.search

import android.app.Application
import com.slideindex.app.util.PinyinHelper
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 拼音首字母检索在**真实索引**上的行为。
 *
 * 与 `SettingsSearchRankTest`（手工构造条目、纯 JVM）互补：那边钉排序档位，这边钉
 * "生成器产出的真实中文标题真的能被首字母搜到"。索引有 600+ 条，抽样 40 条足够覆盖
 * 中文 / 中英混排 / 纯英文三类标题，又不至于让每次单测都跑满全量。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class, qualifiers = "zh-rCN")
class SettingsSearchPinyinTest {

    private val resources get() = RuntimeEnvironment.getApplication().resources
    private val items by lazy { buildSettingsSearchItems(resources) }

    @Test
    fun `sampled row titles are searchable by pinyin initials`() {
        // 用生产代码的 initialKey 生成查询：它坏了测试也会红（查询变成 "#" 时一条都搜不到）。
        // limit 放开到全量，避免命中太多时目标条目被裁掉造成假红。
        val sample = items.filterNot { it.isPage }.map { it.title }.distinct().take(40)
        val failures = sample.filter { title ->
            val initials = PinyinHelper.initialKey(title)
            initials.length >= 2 &&
                rankSettingsSearch(items, initials, limit = items.size).none { it.title == title }
        }
        assertTrue("以下行标题用拼音首字母搜不到：$failures", failures.isEmpty())
    }

    @Test
    fun `page titles are searchable by pinyin initials too`() {
        val pages = items.filter { it.isPage }.map { it.title }.distinct().take(20)
        val failures = pages.filter { title ->
            val initials = PinyinHelper.initialKey(title)
            initials.length >= 2 &&
                rankSettingsSearch(items, initials, limit = items.size).none { it.title == title }
        }
        assertTrue("以下页面标题用拼音首字母搜不到：$failures", failures.isEmpty())
    }
}
