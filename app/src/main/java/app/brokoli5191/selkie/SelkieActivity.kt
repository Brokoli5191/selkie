package app.brokoli5191.selkie

import android.content.Context
import androidx.appcompat.app.AppCompatActivity
import app.brokoli5191.selkie.settings.inSpokenLanguage

/** Every window of Selkie is one, or else it could speak two languages at once. */
abstract class SelkieActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: Context) {
        // If somebody has chosen a language, AppCompat puts that on top.
        super.attachBaseContext(newBase.inSpokenLanguage())
    }
}
