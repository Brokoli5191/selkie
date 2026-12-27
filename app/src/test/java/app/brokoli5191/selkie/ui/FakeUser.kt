package app.brokoli5191.selkie.ui

import android.app.Application
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.core.app.ActivityOptionsCompat
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Shadows.shadowOf

/** Plays the user who gets asked by Android. */
class FakeUser : ActivityResultRegistry(), ActivityResultRegistryOwner {
    override val activityResultRegistry = this

    private val app = ApplicationProvider.getApplicationContext<Application>()

    /** The names of permissions, or the types of files. */
    val questions = mutableListOf<Any?>()
    var saysYes = true

    /** Whether the user takes some time, until [answer]. */
    var isThinking = false
    private var answer: (() -> Unit)? = null

    fun answer() {
        answer?.invoke()
        answer = null
    }

    override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
    ) {
        questions += input
        if (contract is OpenDocument) {
            dispatchResult(requestCode, "content://files/1".toUri())
            return
        }
        answer = {
            if (saysYes) shadowOf(app).grantPermissions(input as String)
            dispatchResult(requestCode, saysYes)
        }
        if (!isThinking) answer()
    }
}
