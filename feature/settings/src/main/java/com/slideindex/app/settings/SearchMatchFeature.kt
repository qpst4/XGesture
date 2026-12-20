package com.slideindex.app.settings

/**
 * 搜索匹配特性（搜索面板与圆环启动器手写共用）。
 *
 * 当前只有简体中文规则：原名 / 别名、汉字逐字拼音首字母，以及同义词原文。
 * [FOLLOW_APP] 表示跟随应用界面语言；应用语言为简体中文时使用该规则。其他语言在
 * 新增对应匹配特性前先回退到简体中文规则，避免现有搜索行为发生回退。
 */
enum class SearchMatchFeature {
    FOLLOW_APP,
    SIMPLIFIED_CHINESE,
    ;

    companion object {
        fun fromStorage(value: String?): SearchMatchFeature =
            entries.firstOrNull { it.name == value } ?: FOLLOW_APP
    }
}
