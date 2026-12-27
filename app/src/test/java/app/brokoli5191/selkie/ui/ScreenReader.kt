package app.brokoli5191.selkie.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityRecord
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import org.robolectric.Shadows.shadowOf
import org.robolectric.util.ReflectionHelpers

/**
 * Hears what Android tells a program like TalkBack: the text of a place that is read out loud when
 * it changes, and the name of a page that comes up. It has to be there before the content is.
 */
class ScreenReader(private val compose: ComposeTestRule, manager: AccessibilityManager) {
    private val android = shadowOf(manager)
    private var heard = 0

    init {
        android.setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
        android.setTouchExplorationEnabled(true)
        android.setEnabled(true)
    }

    /** What there was to hear since the last call, without repetitions. */
    fun listen(): List<String> {
        compose.waitForIdle()
        // Changes are collected for a moment.
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val events = android.sentAccessibilityEvents
        return events.drop(heard).also { heard = events.size }.mapNotNull(::textOf).distinct()
    }

    private fun textOf(event: AccessibilityEvent): String? =
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ->
                event.text.joinToString(" ").takeIf {
                    event.contentChangeTypes and
                        AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_APPEARED != 0
                }

            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                val place = node(idOf(event.sourceNodeId))
                if (place == null || place.liveRegion == View.ACCESSIBILITY_LIVE_REGION_NONE) null
                else textOf(place).ifEmpty { null }
            }

            else -> null
        }

    private fun textOf(node: AccessibilityNodeInfo): String {
        val own = node.contentDescription ?: node.text
        val children =
            (0 until node.childCount).mapNotNull {
                val id =
                    ReflectionHelpers.callInstanceMethod<Long>(
                        node,
                        "getChildId",
                        ReflectionHelpers.ClassParameter.from(Int::class.java, it),
                    )
                node(idOf(id))?.let(::textOf)
            }
        return (listOfNotNull(own) + children).filter { it.isNotEmpty() }.joinToString(" | ")
    }

    private fun node(id: Int): AccessibilityNodeInfo? {
        val view = (compose.onRoot().fetchSemanticsNode().root as ViewRootForTest).view
        return view.accessibilityNodeProvider.createAccessibilityNodeInfo(id)
    }

    private val AccessibilityRecord.sourceNodeId: Long
        get() = ReflectionHelpers.callInstanceMethod(this, "getSourceNodeId")

    /** Android puts the number of the view and the one of the node inside of it into one. */
    private fun idOf(id: Long): Int = (id shr Int.SIZE_BITS).toInt()
}
