package com.slideindex.app.activity

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class ActivityShortcutImageStorageTest {
    private lateinit var context: Context
    private lateinit var storageDir: File

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        storageDir = File(context.filesDir, "shortcut_images")
        storageDir.deleteRecursively()
    }

    @After
    fun tearDown() {
        storageDir.deleteRecursively()
    }

    @Test
    fun importFromUri_copiesBytesIntoPrivateStore() {
        val source = sourceFile("source.png", PNG_RED)

        val storedUri = ActivityShortcutImageStorage.importFromUri(
            context,
            Uri.fromFile(source),
            "shortcut-a",
        )

        assertNotNull(storedUri)
        assertTrue(ActivityShortcutImageSupport.isStoredImageUri(storedUri!!))
        val copy = ActivityShortcutImageStorage.resolveFile(context, storedUri)
        assertNotNull(copy)
        assertTrue(copy!!.isFile)
        assertTrue(copy.readBytes().contentEquals(PNG_RED))
        assertEquals(copy.parentFile, storageDir)
        assertEquals(listOf(copy.name), storageDir.list()?.toList())
        assertNotNull(BitmapFactory.decodeFile(copy.absolutePath))
    }

    @Test
    fun importFromUri_sameShortcutReusesStableTargetAndOverwritesAtomically() {
        val first = ActivityShortcutImageStorage.importFromUri(
            context,
            Uri.fromFile(sourceFile("first.png", PNG_RED)),
            "shortcut-a",
        )
        assertNotNull(first)
        val firstFile = ActivityShortcutImageStorage.resolveFile(context, first!!)

        val second = ActivityShortcutImageStorage.importFromUri(
            context,
            Uri.fromFile(sourceFile("second.png", PNG_BLUE)),
            "shortcut-a",
        )

        assertEquals(first, second)
        assertEquals(firstFile, ActivityShortcutImageStorage.resolveFile(context, second!!))
        assertTrue(firstFile!!.readBytes().contentEquals(PNG_BLUE))
        assertEquals(1, storageDir.list()?.size)

        val other = ActivityShortcutImageStorage.storedUriForShortcut("shortcut-b")
        assertFalse(other == first)
    }

    @Test
    fun importFromUri_missingSourceLeavesExistingCopyUntouched() {
        val storedUri = ActivityShortcutImageStorage.importFromUri(
            context,
            Uri.fromFile(sourceFile("valid.png", PNG_RED)),
            "shortcut-a",
        )
        assertNotNull(storedUri)
        val target = ActivityShortcutImageStorage.resolveFile(context, storedUri!!)
        assertNotNull(target)

        val failed = ActivityShortcutImageStorage.importFromUri(
            context,
            Uri.fromFile(File(context.cacheDir, "missing.png")),
            "shortcut-a",
        )

        assertNull(failed)
        assertTrue(target!!.readBytes().contentEquals(PNG_RED))
        assertEquals(listOf(target.name), storageDir.list()?.toList())
    }

    @Test
    fun resolveFile_rejectsForeignMissingAndTraversalUris() {
        assertNull(ActivityShortcutImageStorage.resolveFile(context, "content://media/example/1"))
        assertNull(ActivityShortcutImageStorage.resolveFile(context, "cebianlocal:../shared_prefs/x.xml"))
        assertNull(ActivityShortcutImageStorage.resolveFile(context, "cebianlocal:not-a-token"))
        assertNull(
            ActivityShortcutImageStorage.loadBitmap(
                context,
                ActivityShortcutImageStorage.storedUriForShortcut("missing"),
            ),
        )
    }

    private fun sourceFile(name: String, bytes: ByteArray): File =
        File(context.cacheDir, name).apply { writeBytes(bytes) }

    private companion object {
        val PNG_RED: ByteArray = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAYAAABytg0kAAAAFUlEQVR4nGP8z8Dwn4GBgYEJRIAwAB8XAgICR7MUAAAAAElFTkSuQmCC",
        )
        val PNG_BLUE: ByteArray = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAYAAABytg0kAAAAFUlEQVR4nGNkYPj/n4GBgYEJRIAwAB0ZAgKxZ5H2AAAAAElFTkSuQmCC",
        )
    }
}
