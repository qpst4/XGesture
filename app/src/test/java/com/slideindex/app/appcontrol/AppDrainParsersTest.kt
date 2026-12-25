package com.slideindex.app.appcontrol

import org.junit.Assert.assertEquals
import org.junit.Test

class AppDrainParsersTest {
    @Test
    fun `cpuinfo aggregates subprocesses by package and ignores unknown`() {
        val output = """
            Load: 1.0 / 2.0 / 3.0
            CPU usage from 120000ms to 0ms ago:
              10% 100/com.example.one: 6% user + 4% kernel / faults: 10 minor
              5.5% 101/com.example.one:worker: 3% user + 2.5% kernel
              2% 200/com.example.two: 1% user + 1% kernel
              99% 1/kworker/0:0H: 0% user + 99% kernel
              0% 300/com.example.two: 0% user + 0% kernel
        """.trimIndent()

        val result = AppDrainParsers.parseCpuInfo(
            output,
            setOf("com.example.one", "com.example.two"),
        )

        assertEquals(listOf("com.example.one", "com.example.two"), result.map { it.packageName })
        assertEquals(15.5f, result[0].percent, 0.001f)
        assertEquals(2, result[0].processCount)
        assertEquals(2f, result[1].percent, 0.001f)
        assertEquals(1, result[1].processCount)
    }

    @Test
    fun `power output attributes WorkSource app uid instead of system wake lock uid`() {
        val output = """
            Wake Locks: size=3
              PARTIAL_WAKE_LOCK     'AudioMix' ACQ=-4m55s362ms LONG (uid=1000 pid=2 ws=WorkSource{ chains=WorkChain{(10001), (1000)}})
              SCREEN_BRIGHT_WAKE_LOCK 'WindowManager/displayId:0' ON_AFTER_RELEASE ACQ=-1m2s3ms (uid=1000 ws=WorkSource{10002 com.example.two})
              PARTIAL_WAKE_LOCK     'Sync' ACQ=-2s (uid=10001 pid=10)
            PowerManagerService.WakeLocks: ref count=1 [unknown]
        """.trimIndent()
        val uidMap = mapOf(
            10_001 to listOf("com.example.one"),
            10_002 to listOf("com.example.two"),
        )

        val result = AppDrainParsers.parseActiveWakeLocks(output, uidMap)

        assertEquals(2, result.size)
        val one = result.first { it.packageName == "com.example.one" }
        assertEquals(2, one.lockCount)
        assertEquals(297_362L, one.totalHeldMs)
        assertEquals(295_362L, one.longestHeldMs)
        assertEquals(setOf("AudioMix", "Sync"), one.names.toSet())
        val two = result.first { it.packageName == "com.example.two" }
        assertEquals(1, two.lockCount)
        assertEquals(62_003L, two.totalHeldMs)
    }

    @Test
    fun `battery stats reads only estimated power section and maps u0a uid`() {
        val output = """
            Time on battery: 1h
              Estimated power use (mAh):
                  Capacity: 5000
                  UID u0a1: 21.5 fg: 12.0 (5m 0s) bg: 4.5 (2m 30s 500ms) fgs: 1.0 (1m) cached: 4.0 (10m 2s)
                  UID u0a2: 8.0 bg: 8.0 (1h 2m 3s)
              Time on battery screen off: 20m
                  UID u0a3: 999.0 fg: 999.0 (9h)
        """.trimIndent()
        val uidMap = mapOf(
            10_001 to listOf("com.example.one"),
            10_002 to listOf("com.example.two"),
            10_003 to listOf("com.example.ignored"),
        )

        val result = AppDrainParsers.parseBatteryUsage(output, uidMap)

        assertEquals(listOf("com.example.one", "com.example.two"), result.map { it.packageName })
        assertEquals(21.5f, result[0].estimatedMah, 0.001f)
        assertEquals(300_000L, result[0].foregroundMs)
        assertEquals(150_500L, result[0].backgroundMs)
        assertEquals(60_000L, result[0].foregroundServiceMs)
        assertEquals(602_000L, result[0].cachedMs)
        assertEquals(8f, result[1].estimatedMah, 0.001f)
        assertEquals(3_723_000L, result[1].backgroundMs)
    }

    @Test
    fun `duration parser handles spaces and compact composite units`() {
        assertEquals(4_253_643L, AppDrainParsers.parseDurationToMs("1h 10m 53s 643ms"))
        assertEquals(295_362L, AppDrainParsers.parseDurationToMs("-4m55s362ms"))
        assertEquals(62_003L, AppDrainParsers.parseDurationToMs("-1m2s3ms"))
        assertEquals("4m 55s", AppDrainParsers.formatDurationCompact(295_362L))
        assertEquals("1h 2m", AppDrainParsers.formatDurationCompact(3_723_000L))
        assertEquals("0s", AppDrainParsers.formatDurationCompact(0L))
    }

    @Test
    fun `cpu ps section adds lifetime time and marks background heat hog`() {
        val output = """
            10% 100/com.example.one: 6% user + 4% kernel
            ===PS===
              %CPU     TIME NAME
               0.5 00:01:05 com.example.one
               0.2 00:00:20 com.example.one:worker
               0.0 00:00:20 com.example.other
        """.trimIndent()

        val result = AppDrainParsers.parseCpuInfo(
            output = output,
            knownPackages = setOf("com.example.one", "com.example.other"),
            foregroundMinutes = mapOf("com.example.one" to 1L, "com.example.other" to 100L),
        )

        val one = result.first { it.packageName == "com.example.one" }
        assertEquals(10f, one.percent, 0.001f)
        assertEquals(85L, one.cpuTimeSec)
        assertEquals(1L, one.foregroundMinutes)
        assertEquals(true, one.backgroundHog)
        assertEquals(1, one.processCount)
    }
}
