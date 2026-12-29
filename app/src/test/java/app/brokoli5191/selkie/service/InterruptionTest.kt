package app.brokoli5191.selkie.service

import android.app.ApplicationExitInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InterruptionTest {
    private fun interruption(
        reason: Int?,
        hasCrashed: Boolean = false,
        maySavePower: Boolean = true,
    ) = Interruption.of(reason, hasCrashed, maySavePower)

    @Test
    fun `whoever has ended the app does not have to hear it`() =
        assertNull(interruption(ApplicationExitInfo.REASON_USER_REQUESTED))

    @Test
    fun `does not guess if Android knows it`() {
        val reasons =
            mapOf(
                ApplicationExitInfo.REASON_LOW_MEMORY to Interruption.Memory,
                ApplicationExitInfo.REASON_PACKAGE_UPDATED to Interruption.Update,
                ApplicationExitInfo.REASON_CRASH to Interruption.Crash,
                ApplicationExitInfo.REASON_CRASH_NATIVE to Interruption.Crash,
                ApplicationExitInfo.REASON_ANR to Interruption.Crash,
                ApplicationExitInfo.REASON_PERMISSION_CHANGE to Interruption.Unknown,
            )

        assertEquals(reasons, reasons.mapValues { (reason, _) -> interruption(reason) })
    }

    @Test
    fun `it was hardly to save power if the user has allowed everything`() {
        for (reason in
            listOf(
                null,
                ApplicationExitInfo.REASON_OTHER,
                ApplicationExitInfo.REASON_SIGNALED,
                ApplicationExitInfo.REASON_FREEZER,
            )) {
            assertEquals(Interruption.Power, interruption(reason))
            assertEquals(Interruption.Unknown, interruption(reason, maySavePower = false))
        }
    }

    // Selkie ends itself as soon as it has written its report.
    @Test
    fun `knows a crash by its report`() =
        assertEquals(
            Interruption.Crash,
            interruption(ApplicationExitInfo.REASON_SIGNALED, hasCrashed = true),
        )
}
