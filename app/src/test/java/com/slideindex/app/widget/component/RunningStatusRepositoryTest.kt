package com.slideindex.app.widget.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RunningStatusRepositoryTest {
    @Test
    fun `parsePidSwapMb reads per-process VmSwap only`() {
        val section = """
            /proc/101/status:VmSwap:	         0 kB
            /proc/202/status:VmSwap:	      1536 kB
            /proc/303/status:VmRSS:	      2048 kB
            /proc/404/status:VmSwap:	      12,288 kB
            /proc/505/status:VmSwap:	      4096 kB
            /proc/606/status:VmSwap:	      4096 kB
        """.trimIndent()

        val parsed = RunningStatusRepository.parsePidSwapMb(section)

        assertEquals(mapOf(202 to 1.5f, 404 to 12f, 505 to 4f, 606 to 4f), parsed)
        assertNull(parsed[101])
    }
}
