package app.brokoli5191.selkie.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityRecord
import androidx.compose.ui.test.junit4.ComposeTestRule
import org.robolectric.Shadows.shadowOf
import org.robolectric.util.ReflectionHelpers

/**
 * Hears what Android tells a program like TalkBack: the text of a place that is read out loud when
 * it changes, and the name of a page that comes up. It has to be there before the content is.
 */
class ScreenReader(private val compose: ComposeTestRule, activity: Activity) {
    private val heard = mutableListOf<String>()

    // It asks what stands there as soon as something changes, and not when everything is at rest.
    private val ear =
        object : View.AccessibilityDelegate() {
            override fun onRequestSendAccessibilityEvent(
                host: ViewGroup,
                child: View,
                event: AccessibilityEvent,
            ): Boolean {
                // The same once more, right after it, is not read again.
                val view = (child as ViewGroup).getChildAt(0)
                view.textOf(event)?.takeIf { it != heard.lastOrNull() }?.let(heard::add)
                return super.onRequestSendAccessibilityEvent(host, child, event)
            }
        }

    init {
        val manager = shadowOf(activity.getSystemService(AccessibilityManager::class.java))
        manager.setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
        manager.setTouchExplorationEnabled(true)
        manager.setEnabled(true)
        activity.findViewById<View>(android.R.id.content).accessibilityDelegate = ear
    }

    /** What there was to hear since the last call, until everything is at rest. */
    fun listen(): List<String> {
        // Between two frames there is time for other things on a phone as well.
        repeat(FRAMES) {
            compose.mainClock.advanceTimeByFrame()
            shadowOf(Looper.getMainLooper()).idle()
        }
        return heard.toList().also { heard.clear() }
    }

    private fun View.textOf(event: AccessibilityEvent): String? =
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

    private fun View.textOf(node: AccessibilityNodeInfo): String {
        val own = node.contentDescription ?: node.text
        val children =
            (0 until node.childCount).mapNotNull {
                val id =
                    ReflectionHelpers.callInstanceMethod<Long>(
                        node,
                        "getChildId",
                        ReflectionHelpers.ClassParameter.from(Int::class.java, it),
                    )
                node(idOf(id))?.let { child -> textOf(child) }
            }
        return (listOfNotNull(own) + children).filter { it.isNotEmpty() }.joinToString(" | ")
    }

    private fun View.node(id: Int): AccessibilityNodeInfo? =
        accessibilityNodeProvider.createAccessibilityNodeInfo(id)

    private val AccessibilityRecord.sourceNodeId: Long
        get() = ReflectionHelpers.callInstanceMethod(this, "getSourceNodeId")

    /** Android puts the number of the view and the one of the node inside of it into one. */
    private fun idOf(id: Long): Int = (id shr Int.SIZE_BITS).toInt()

    private companion object {
        /** More than a second. */
        const val FRAMES = 75
    }
}
