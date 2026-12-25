package com.slideindex.app.appcontrol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppNetworkControlTest {
    @Test
    fun `batch query keeps only valid unique package names`() {
        val command = AppNetworkControl.buildBatchQueryCommand(
            listOf(
                "com.example.one",
                "com.example.one",
                "not a package",
                "com.bad;rm -rf /",
                "com.example.two",
            )
        )
        assertEquals(
            "cmd connectivity get-package-networking-enabled 'com.example.one'; " +
                "cmd connectivity get-package-networking-enabled 'com.example.two'",
            command,
        )
    }

    @Test
    fun `chain enabled output uses actual nested state`() {
        assertEquals(true, AppNetworkControl.parseChainEnabled("chain:enabled\n"))
        assertEquals(false, AppNetworkControl.parseChainEnabled("chain:disabled\n"))
        assertNull(AppNetworkControl.parseChainEnabled("permission denied"))
    }

    @Test
    fun `blocked state parser handles prefixed output allow deny and unknown lines`() {
        val output = """
            已降级为 adb/shell 身份com.example.one:deny
            com.example.two:allow
            com.example.other:deny
            android.content.pm.PackageManager${'$'}NameNotFoundException: missing
        """.trimIndent()

        val result = AppNetworkControl.parseBlockedStates(
            output,
            setOf("com.example.one", "com.example.two", "com.example.three"),
        )

        assertEquals(mapOf("com.example.one" to true, "com.example.two" to false), result)
        assertFalse(result.containsKey("com.example.other"))
        assertTrue(AppNetworkControl.isValidPackageName("com.example.one"))
        assertFalse(AppNetworkControl.isValidPackageName("com.example.one;echo"))
    }
}
