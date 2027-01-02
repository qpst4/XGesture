package com.slideindex.app.shizuku

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShellAttributionTest {
    @Test fun onlyShellUidUsesShellAttributionPackage() {
        assertEquals("com.android.shell", ShellAttribution.packageNameForUid(2000))
        assertNull(ShellAttribution.packageNameForUid(0))
        assertNull(ShellAttribution.packageNameForUid(1000))
        assertNull(ShellAttribution.packageNameForUid(10123))
    }
}
