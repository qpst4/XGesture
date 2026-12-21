package com.slideindex.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InjectTextTagFilterTest {

    private val groupId = "g1"
    private val tags = listOf(
        InjectTextTag(id = "t1", groupId = groupId, name = "一级A", order = 1),
        InjectTextTag(id = "t1a", groupId = groupId, parentId = "t1", name = "子A1", order = 0),
        InjectTextTag(id = "t1b", groupId = groupId, parentId = "t1", name = "子A2", order = 1),
        InjectTextTag(id = "t2", groupId = groupId, name = "一级B", order = 0),
        InjectTextTag(id = "t2a", groupId = groupId, parentId = "t2", name = "子B1", order = 0),
    )
    private val entries = listOf(
        entry("e-direct", null),
        entry("e-t1", "t1"),
        entry("e-t1a", "t1a"),
        entry("e-t1b", "t1b"),
        entry("e-t2", "t2"),
        entry("e-t2a", "t2a"),
    )

    private fun entry(id: String, tagId: String?) = InjectTextEntry(
        id = id,
        groupId = groupId,
        name = id,
        tagId = tagId,
    )

    private fun visible(t1: String?, t2: String?) =
        injectTextEntriesForTag(entries, tags, t1, t2).map { it.id }.toSet()

    @Test
    fun topLevelAllShowsEveryEntryInGroupIncludingDirectAndChildren() {
        assertEquals(
            setOf("e-direct", "e-t1", "e-t1a", "e-t1b", "e-t2", "e-t2a"),
            visible(null, null),
        )
    }

    @Test
    fun topLevelTagWithSecondLevelAllShowsThatTagAndItsChildren() {
        assertEquals(setOf("e-t1", "e-t1a", "e-t1b"), visible("t1", null))
    }

    @Test
    fun secondLevelTagShowsOnlyItsOwnEntries() {
        assertEquals(setOf("e-t1a"), visible("t1", "t1a"))
    }

    @Test
    fun secondLevelAllDoesNotIncludeDirectEntriesOfGroup() {
        assertTrue("e-direct" !in visible("t1", null))
    }

    @Test
    fun topLevelTagsSortedByOrderAndChildrenGroupedByParent() {
        assertEquals(listOf("t2", "t1"), injectTextTopLevelTags(tags, groupId).map { it.id })
        assertEquals(listOf("t1a", "t1b"), injectTextChildTags(tags, "t1").map { it.id })
        assertTrue(injectTextChildTags(tags, null).isEmpty())
    }
}
