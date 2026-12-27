package app.brokoli5191.selkie.ui.settings

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performSemanticsAction

/**
 * Like a tap, but without the ripple. That would still fade in one picture and be gone in another.
 */
internal fun SemanticsNodeInteraction.press() = performSemanticsAction(SemanticsActions.OnClick)
