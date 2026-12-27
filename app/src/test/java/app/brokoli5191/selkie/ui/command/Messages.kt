package app.brokoli5191.selkie.ui.command

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule

internal fun ComposeTestRule.hasMessage(text: String): Boolean =
    onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
