// i18n-ignore-file: 多音字词组是搜索/排序匹配数据，不是 UI 文案。

package com.slideindex.app.util

import net.sourceforge.pinyin4j.PinyinHelper as Pinyin4j
import net.sourceforge.pinyin4j.format.HanyuPinyinCaseType
import net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat
import net.sourceforge.pinyin4j.format.HanyuPinyinToneType
import net.sourceforge.pinyin4j.format.HanyuPinyinVCharType
import java.util.concurrent.ConcurrentHashMap

object PinyinHelper {
    private val format = HanyuPinyinOutputFormat().apply {
        caseType = HanyuPinyinCaseType.LOWERCASE
        toneType = HanyuPinyinToneType.WITHOUT_TONE
        vCharType = HanyuPinyinVCharType.WITH_V
    }

    /**
     * 单字默认读音修正：pinyin4j 的多音字顺序并不等于最常用读音。
     *
     * 例如「给」第一个读音是 ji，日常「给力 / 给你」却读 gei；「壳」第一个是 qiao，
     * 「外壳 / 贝壳」读 ke。只在词组表没有覆盖时兜底。
     */
    private val defaultReadings: Map<Char, String> = mapOf(
        '给' to "gei",
        '壳' to "ke",
        '吓' to "xia",
        '刹' to "sha",
        '颤' to "chan",
        '靓' to "liang",
        '曝' to "bao",
    )

    /**
     * 常见多音字词组的正确读音。
     *
     * 搜索 / 排序只看首字母时，错的往往不是拼写而是**首字母**（调 D/T、重 Z/C、
     * 长 Z/C、行 X/H、乐 L/Y、藏 Z/C、弹 D/T、给 G/J……）。这里只收 UI、动作名和
     * 常见应用名里真正会出现的词；未收录的词仍回落到单字默认读音。
     *
     * 读音用空格分隔音节，`sortKey` 去掉空格拼接、`initialKey` 取每个音节首字母。
     */
    private val phraseReadings: Map<String, String> = mapOf(
        // 调：diao / tiao
        "调节" to "tiao jie",
        "调整" to "tiao zheng",
        "调试" to "tiao shi",
        "调音" to "tiao yin",
        "调色" to "tiao se",
        "调光" to "tiao guang",
        "调频" to "tiao pin",
        "调温" to "tiao wen",
        "调压" to "tiao ya",
        "调校" to "tiao jiao",
        "调速" to "tiao su",
        "调焦" to "tiao jiao",
        "调皮" to "tiao pi",
        "调侃" to "tiao kan",
        "空调" to "kong tiao",
        "协调" to "xie tiao",
        // 重：zhong / chong
        "重新" to "chong xin",
        "重启" to "chong qi",
        "重置" to "chong zhi",
        "重复" to "chong fu",
        "重叠" to "chong die",
        "重庆" to "chong qing",
        "重连" to "chong lian",
        "重试" to "chong shi",
        "重命名" to "chong ming ming",
        "重装" to "chong zhuang",
        "重做" to "chong zuo",
        "重开" to "chong kai",
        "重温" to "chong wen",
        "重构" to "chong gou",
        "重写" to "chong xie",
        "重定向" to "chong ding xiang",
        "重建" to "chong jian",
        "重排" to "chong pai",
        "重传" to "chong chuan",
        "重发" to "chong fa",
        "重播" to "chong bo",
        "重演" to "chong yan",
        "重聚" to "chong ju",
        "重生" to "chong sheng",
        "重来" to "chong lai",
        "重名" to "chong ming",
        "重逢" to "chong feng",
        // 长：zhang / chang
        "长按" to "chang an",
        "长度" to "chang du",
        "长短" to "chang duan",
        "长距" to "chang ju",
        "长截图" to "chang jie tu",
        "长图" to "chang tu",
        "长期" to "chang qi",
        "长城" to "chang cheng",
        "长条" to "chang tiao",
        "长发" to "chang fa",
        "长边" to "chang bian",
        "长宽" to "chang kuan",
        "长处" to "chang chu",
        "长春" to "chang chun",
        "长沙" to "chang sha",
        "长治" to "chang zhi",
        "长安" to "chang an",
        "长江" to "chang jiang",
        "长乐" to "chang le",
        "长假" to "chang jia",
        "长跑" to "chang pao",
        "长廊" to "chang lang",
        "长年" to "chang nian",
        // 行：xing / hang
        "银行" to "yin hang",
        "行业" to "hang ye",
        "行长" to "hang zhang",
        "行号" to "hang hao",
        "行高" to "hang gao",
        "行数" to "hang shu",
        "行距" to "hang ju",
        "行列" to "hang lie",
        "行情" to "hang qing",
        "商行" to "shang hang",
        "分行" to "fen hang",
        "支行" to "zhi hang",
        "总行" to "zong hang",
        "换行" to "huan hang",
        "单行" to "dan hang",
        "多行" to "duo hang",
        "首行" to "shou hang",
        "末行" to "mo hang",
        "内行" to "nei hang",
        "外行" to "wai hang",
        "行家" to "hang jia",
        "行当" to "hang dang",
        "行话" to "hang hua",
        "行规" to "hang gui",
        // 乐：le / yue
        "音乐" to "yin yue",
        "乐器" to "yue qi",
        "乐曲" to "yue qu",
        "乐队" to "yue dui",
        "乐团" to "yue tuan",
        "乐章" to "yue zhang",
        "乐谱" to "yue pu",
        "乐理" to "yue li",
        "民乐" to "min yue",
        "声乐" to "sheng yue",
        "配乐" to "pei yue",
        "奏乐" to "zou yue",
        "管弦乐" to "guan xian yue",
        "交响乐" to "jiao xiang yue",
        "乐坛" to "yue tan",
        "乐迷" to "yue mi",
        "乐手" to "yue shou",
        // 藏：zang / cang
        "隐藏" to "yin cang",
        "收藏" to "shou cang",
        "藏品" to "cang pin",
        "藏匿" to "cang ni",
        "藏书" to "cang shu",
        "储藏" to "chu cang",
        "冷藏" to "leng cang",
        "矿藏" to "kuang cang",
        "躲藏" to "duo cang",
        "埋藏" to "mai cang",
        "捉迷藏" to "zhuo mi cang",
        "藏起来" to "cang qi lai",
        "藏身" to "cang shen",
        "藏宝" to "cang bao",
        // 弹：dan / tan
        "弹窗" to "tan chuang",
        "弹出" to "tan chu",
        "弹开" to "tan kai",
        "弹起" to "tan qi",
        "弹性" to "tan xing",
        "弹跳" to "tan tiao",
        "弹奏" to "tan zou",
        "弹琴" to "tan qin",
        "弹丸" to "tan wan",
        "弹射" to "tan she",
        "弹指" to "tan zhi",
        "弹拨" to "tan bo",
        "弹唱" to "tan chang",
        "弹劾" to "tan he",
        // 便：bian / pian
        "便宜" to "pian yi",
        "大腹便便" to "da fu pian pian",
        // 传：chuan / zhuan
        "传记" to "zhuan ji",
        "自传" to "zi zhuan",
        "传略" to "zhuan lue",
        "水浒传" to "shui hu zhuan",
        "外传" to "wai zhuan",
        "正传" to "zheng zhuan",
        // 参：can / shen / cen
        "人参" to "ren shen",
        "党参" to "dang shen",
        "海参" to "hai shen",
        "西洋参" to "xi yang shen",
        "参茸" to "shen rong",
        "参差" to "cen ci",
        // 朝：chao / zhao
        "朝霞" to "zhao xia",
        "朝夕" to "zhao xi",
        "朝露" to "zhao lu",
        "朝气" to "zhao qi",
        "今朝" to "jin zhao",
        // 校：xiao / jiao
        "校对" to "jiao dui",
        "校正" to "jiao zheng",
        "校准" to "jiao zhun",
        "校订" to "jiao ding",
        "校场" to "jiao chang",
        "校官" to "jiao guan",
        "校尉" to "jiao wei",
        // 宿：su / xiu
        "星宿" to "xing xiu",
        "一宿" to "yi xiu",
        "半宿" to "ban xiu",
        "整宿" to "zheng xiu",
        "住一宿" to "zhu yi xiu",
        // 会：hui / kuai
        "会计" to "kuai ji",
        "财会" to "cai kuai",
        // 强：qiang / jiang
        "倔强" to "jue jiang",
        // 圈：quan / juan
        "羊圈" to "yang juan",
        "猪圈" to "zhu juan",
        "牛圈" to "niu juan",
        "马圈" to "ma juan",
        "圈养" to "juan yang",
        "圈舍" to "juan she",
        // 卡：ka / qia
        "关卡" to "guan qia",
        "卡子" to "qia zi",
        "哨卡" to "shao qia",
        "边卡" to "bian qia",
        "卡脖子" to "qia bo zi",
        "卡壳" to "qia ke",
        // 厦：sha / xia
        "厦门" to "xia men",
        "厦大" to "xia da",
        // 屏：ping / bing
        "屏息" to "bing xi",
        "屏气" to "bing qi",
        "屏住" to "bing zhu",
        "屏除" to "bing chu",
        "屏退" to "bing tui",
        // 系：xi / ji
        "系鞋带" to "ji xie dai",
        "系上" to "ji shang",
        "系紧" to "ji jin",
        "系好" to "ji hao",
        "系扣" to "ji kou",
        "系领带" to "ji ling dai",
        // 伽：jia / ga / qie
        "伽马" to "ga ma",
        "伽蓝" to "qie lan",
        // 率：lv / shuai
        "率领" to "shuai ling",
        "率直" to "shuai zhi",
        "草率" to "cao shuai",
        "坦率" to "tan shuai",
        "表率" to "biao shuai",
        "轻率" to "qing shuai",
        "直率" to "zhi shuai",
        "统率" to "tong shuai",
        "率先" to "shuai xian",
        "率性" to "shuai xing",
        "率真" to "shuai zhen",
        // 提：ti / di
        "提防" to "di fang",
        // 泊：bo / po
        "湖泊" to "hu po",
        "血泊" to "xue po",
        // 给：gei（默认） / ji
        "给予" to "ji yu",
        "给与" to "ji yu",
        "供给" to "gong ji",
        "自给" to "zi ji",
        "给养" to "ji yang",
        "补给" to "bu ji",
        "配给" to "pei ji",
        "给水" to "ji shui",
        "给排水" to "ji pai shui",
        // 壳：ke（默认） / qiao
        "地壳" to "di qiao",
        "甲壳" to "jia qiao",
        "金蝉脱壳" to "jin chan tuo qiao",
        "脱壳" to "tuo qiao",
        // 吓：xia（默认） / he
        "恐吓" to "kong he",
        "恫吓" to "dong he",
        // 刹：sha（默认） / cha
        "刹那" to "cha na",
        "古刹" to "gu cha",
        "宝刹" to "bao cha",
        // 颤：chan（默认） / zhan
        "颤栗" to "zhan li",
        "打颤" to "da zhan",
        // 靓：liang（默认） / jing
        "靓妆" to "jing zhuang",
        // 曝：bao（默认） / pu
        "曝晒" to "pu shai",
        "一曝十寒" to "yi pu shi han",
        // 粘：zhan（默认） / nian
        "粘性" to "nian xing",
        "粘液" to "nian ye",
        "粘土" to "nian tu",
        "粘稠" to "nian chou",
        "粘米" to "nian mi",
        "粘糊" to "nian hu",
        "发粘" to "fa nian",
        "粘住" to "nian zhu",
        // 其他常见词
        "单于" to "chan yu",
        "单县" to "shan xian",
        "千乘" to "qian sheng",
        "盛饭" to "cheng fan",
        "盛汤" to "cheng tang",
        "盛水" to "cheng shui",
        "盛满" to "cheng man",
        "盛菜" to "cheng cai",
        "般若" to "bo re",
        "扁舟" to "pian zhou",
        "复辟" to "fu bi",
        "辟邪" to "bi xie",
        "辟谷" to "bi gu",
        "伺候" to "ci hou",
        "纤夫" to "qian fu",
        "拉纤" to "la qian",
        "弄堂" to "long tang",
        "里弄" to "li long",
        "殷红" to "yan hong",
        "龟裂" to "jun lie",
        "龟兹" to "qiu ci",
        "句读" to "ju dou",
        "高句丽" to "gao gou li",
        "蛤蜊" to "ge li",
        "蚌埠" to "beng bu",
        "磅礴" to "pang bo",
        "秘鲁" to "bi lu",
        "奇数" to "ji shu",
        "奇偶" to "ji ou",
        "畜牧" to "xu mu",
        "畜牲" to "chu sheng",
        "藤蔓" to "teng wan",
        "折本" to "she ben",
        "光栅" to "guang shan",
        "雪茄" to "xue jia",
        "首都" to "shou du",
        "成都" to "cheng du",
        "都市" to "du shi",
        "了解" to "liao jie",
        "了不起" to "liao bu qi",
        "为了" to "wei le",
        "除了" to "chu le",
    )

    private data class PhraseReading(
        val phrase: String,
        val pinyin: String,
        val initials: String,
    )

    private val phraseTable: Map<Char, List<PhraseReading>> = buildMap<Char, MutableList<PhraseReading>> {
        phraseReadings.forEach { (phrase, spacedPinyin) ->
            val syllables = spacedPinyin.split(' ').filter { it.isNotEmpty() }
            val pinyin = syllables.joinToString("")
            val initials = syllables.joinToString("") { it.first().toString() }
            getOrPut(phrase.first()) { mutableListOf() } +=
                PhraseReading(phrase, pinyin, initials)
        }
        values.forEach { list -> list.sortByDescending { it.phrase.length } }
    }

    /**
     * 单字拼音缓存。
     *
     * pinyin4j 每次调用都要查表，而列表排序 / 搜索会对同一批汉字重复调用上千次
     * （应用抽屉、克隆应用、冻结列表、设置搜索、系统设置匹配都走这里）。汉字在 BMP 内
     * 数量有限（约 2 万），按字符缓存不设淘汰也不会失控；用 [ConcurrentHashMap] 是因为
     * 调用点分布在 Repository、Compose 与后台排序线程。
     *
     * 常用多音字词组由 [phraseReadings] 先行消歧；没有命中词组时，单字读音取
     * [defaultReadings] 的修正值，否则退回 pinyin4j 的第一个读音。缓存只存单字这个
     * 最终结果，所以调用次数不会改变读音。
     */
    private val pinyinCache = ConcurrentHashMap<Char, String>()

    private fun pinyinOf(char: Char): String = pinyinCache.getOrPut(char) {
        defaultReadings[char] ?: runCatching {
            Pinyin4j.toHanyuPinyinStringArray(char, format)
        }.getOrNull()?.firstOrNull().orEmpty()
    }

    private fun phraseAt(text: String, index: Int): PhraseReading? =
        phraseTable[text[index]]?.firstOrNull { text.startsWith(it.phrase, index) }

    fun firstLetter(label: String): Char {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return '#'
        val c = trimmed.first()
        return when {
            c in 'A'..'Z' -> c
            c in 'a'..'z' -> c.uppercaseChar()
            isChinese(c) -> {
                val phrase = phraseAt(trimmed, 0)
                (phrase?.initials?.firstOrNull() ?: pinyinOf(c).firstOrNull())
                    ?.uppercaseChar()
                    ?: '#'
            }
            c.isDigit() -> '#'
            else -> '#'
        }
    }

    fun sortKey(label: String): String {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return "#"
        val builder = StringBuilder()
        var index = 0
        while (index < trimmed.length) {
            val phrase = phraseAt(trimmed, index)
            if (phrase != null) {
                builder.append(phrase.pinyin)
                index += phrase.phrase.length
                continue
            }
            val ch = trimmed[index]
            when {
                ch in 'A'..'Z' || ch in 'a'..'z' -> builder.append(ch.lowercaseChar())
                isChinese(ch) -> builder.append(pinyinOf(ch))
                ch.isDigit() -> builder.append(ch)
            }
            index++
        }
        return builder.toString().ifEmpty { "#" }
    }

    fun initialKey(label: String): String {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return "#"
        val builder = StringBuilder()
        var index = 0
        while (index < trimmed.length) {
            val phrase = phraseAt(trimmed, index)
            if (phrase != null) {
                builder.append(phrase.initials)
                index += phrase.phrase.length
                continue
            }
            val ch = trimmed[index]
            when {
                ch in 'A'..'Z' || ch in 'a'..'z' -> builder.append(ch.lowercaseChar())
                isChinese(ch) -> pinyinOf(ch).firstOrNull()?.let(builder::append)
                ch.isDigit() -> builder.append(ch)
            }
            index++
        }
        return builder.toString().ifEmpty { "#" }
    }

    private fun isChinese(c: Char): Boolean {
        val block = Character.UnicodeBlock.of(c)
        return block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
            block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
            block == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS
    }
}
