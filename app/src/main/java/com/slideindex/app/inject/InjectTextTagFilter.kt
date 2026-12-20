package com.slideindex.app.inject

/**
 * 按当前选中的两层标签过滤分组的条目（纯函数，便于单测）。
 *
 * - 第一层选「全部」（[selectedTag1Id] == null）：显示分组内全部条目
 *   （含直接挂在分组下的、第一层标签下的、第二层标签下的）；
 * - 第一层选中某标签、第二层选「全部」：显示该第一层标签及其所有子标签下的条目；
 * - 第二层选中某标签：只显示该第二层标签下的条目。
 */
fun injectTextEntriesForTag(
    entries: List<InjectTextEntry>,
    tags: List<InjectTextTag>,
    selectedTag1Id: String?,
    selectedTag2Id: String?,
): List<InjectTextEntry> {
    if (selectedTag1Id == null) return entries
    if (selectedTag2Id != null) {
        return entries.filter { it.tagId == selectedTag2Id }
    }
    val childIds = tags.filter { it.parentId == selectedTag1Id }.mapTo(HashSet()) { it.id }
    return entries.filter { it.tagId == selectedTag1Id || it.tagId in childIds }
}

/** 第一层标签：某分组下，按 order 排序。 */
fun injectTextTopLevelTags(tags: List<InjectTextTag>, groupId: String?): List<InjectTextTag> =
    tags.filter { it.groupId == groupId && it.parentId == null }.sortedBy { it.order }

/** 第二层标签：某第一层标签下，按 order 排序。 */
fun injectTextChildTags(tags: List<InjectTextTag>, parentId: String?): List<InjectTextTag> =
    if (parentId == null) emptyList()
    else tags.filter { it.parentId == parentId }.sortedBy { it.order }
