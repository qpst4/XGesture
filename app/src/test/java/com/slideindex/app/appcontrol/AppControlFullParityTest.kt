package com.slideindex.app.appcontrol

import com.slideindex.app.widget.component.RunningStatusRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppControlFullParityTest {
    private val now = 1_800_000_000_000L
    private val day = 86_400_000L
    private val month = 2_629_800_000L

    @Test
    fun `hygiene marks low sdk stale and dormant only when usage is reliable`() {
        val evaluation = AppHygieneScanner.evaluate(
            targetSdkVersion = 29,
            lastUpdateTime = now - 14 * month,
            firstInstallTime = now - 500 * day,
            lastUsedTime = now - 40 * day,
            usageReliable = true,
            now = now,
        )

        assertTrue(evaluation.flags and AppHygieneScanner.FLAG_LOW_SDK != 0)
        assertTrue(evaluation.flags and AppHygieneScanner.FLAG_STALE != 0)
        assertTrue(evaluation.flags and AppHygieneScanner.FLAG_DORMANT_30 != 0)
        assertTrue(evaluation.flags and AppHygieneScanner.FLAG_DORMANT_90 == 0)
        assertEquals(40, evaluation.daysSinceUsed)
    }

    @Test
    fun `hygiene never fabricates dormant without usage access`() {
        val evaluation = AppHygieneScanner.evaluate(
            targetSdkVersion = 35,
            lastUpdateTime = now - 10 * day,
            firstInstallTime = now - 500 * day,
            lastUsedTime = null,
            usageReliable = false,
            now = now,
        )

        assertEquals(0, evaluation.flags)
        assertEquals(null, evaluation.daysSinceUsed)
        assertFalse(evaluation.noUsageRecord)
    }

    @Test
    fun `hygiene treats an aged install with no usage record as hard dormant`() {
        val evaluation = AppHygieneScanner.evaluate(
            targetSdkVersion = 35,
            lastUpdateTime = now - 10 * day,
            firstInstallTime = now - 61 * day,
            lastUsedTime = null,
            usageReliable = true,
            now = now,
        )

        assertTrue(evaluation.noUsageRecord)
        assertTrue(evaluation.flags and AppHygieneScanner.FLAG_DORMANT_90 != 0)
    }

    @Test
    fun `privacy score applies critical cap and enforced firewall discount`() {
        val declared = setOf(
            android.Manifest.permission.INTERNET,
            android.Manifest.permission.RECORD_AUDIO,
        )
        val critical = AppPrivacyProfiler.evaluate(
            PrivacyRubricInputs(
                requested = declared,
                granted = declared,
                firewallBlocked = false,
                firewallEnforced = false,
                isDebuggable = false,
                usesCleartext = false,
                targetSdk = 35,
                trackerCount = 0,
            )
        )
        assertEquals(45, critical.score)
        assertEquals(45, critical.capApplied)

        val blocked = AppPrivacyProfiler.evaluate(
            PrivacyRubricInputs(
                requested = setOf(android.Manifest.permission.INTERNET),
                granted = setOf(android.Manifest.permission.INTERNET),
                firewallBlocked = true,
                firewallEnforced = true,
                isDebuggable = false,
                usesCleartext = false,
                targetSdk = 35,
                trackerCount = 0,
            )
        )
        assertEquals(96, blocked.score)
    }

    @Test
    fun `pss parser maps pid to kB and active ram formula clamps at 35 percent`() {
        val section = """
                100,000K: com.example.one (pid 100 / activities)
                 50,000K: com.example.one:worker (pid 101)
                 30,000K: com.example.two (pid 200) (user 999)
                 25,000K: com.example.zero (pid 300)
        """.trimIndent()

        val pssKb = RunningStatusRepository.parsePssByPidKb(section)
        assertEquals(100_000f, pssKb.getValue(100), 0.01f)
        assertEquals(50_000f, pssKb.getValue(101), 0.01f)
        assertEquals(30_000f, pssKb.getValue(200), 0.01f)
        assertEquals(25_000f, pssKb.getValue(300), 0.01f)
        assertEquals(87.65625f, AppSpaceScanner.activePssRamMb(100_000f / 1024f, 10f), 0.01f)
        assertEquals(0.35f * 30_000f / 1024f, AppSpaceScanner.activePssRamMb(30_000f / 1024f, 200f), 0.01f)
    }
}
