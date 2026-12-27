package app.brokoli5191.selkie.ui.settings

import android.app.StatusBarManager
import app.brokoli5191.selkie.R
import org.junit.Assert.assertEquals
import org.junit.Test

class TileOfferTest {
    @Test
    fun `there is an answer for whatever becomes of the tile`() {
        val outcomes =
            mapOf(
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED to R.string.tile_added,
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED to R.string.tile_exists,
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED to R.string.tile_not_added,
                StatusBarManager.TILE_ADD_REQUEST_ERROR_MISMATCHED_PACKAGE to R.string.tile_failed,
                StatusBarManager.TILE_ADD_REQUEST_ERROR_BAD_COMPONENT to R.string.tile_failed,
                StatusBarManager.TILE_ADD_REQUEST_ERROR_NOT_CURRENT_USER to R.string.tile_failed,
                StatusBarManager.TILE_ADD_REQUEST_ERROR_APP_NOT_IN_FOREGROUND to
                    R.string.tile_failed,
                StatusBarManager.TILE_ADD_REQUEST_ERROR_NO_STATUS_BAR_SERVICE to
                    R.string.tile_failed,
            )

        assertEquals(outcomes, outcomes.mapValues { (result, _) -> tileOutcome(result) })
    }

    // The question is on the screen already, and its answer comes later.
    @Test
    fun `a second tap changes nothing`() {
        assertEquals(
            null,
            tileOutcome(StatusBarManager.TILE_ADD_REQUEST_ERROR_REQUEST_IN_PROGRESS),
        )
    }
}
