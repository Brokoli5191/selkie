package app.brokoli5191.selkie.ui

import android.graphics.Insets
import android.view.WindowInsets
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge

/** Robolectric has no keyboard that takes a part of the window. Call this on the main thread. */
fun ComponentActivity.showKeyboard(height: Int = 900) {
    val insets =
        WindowInsets.Builder()
            .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, height))
            .setVisible(WindowInsets.Type.ime(), true)
            .build()
    enableEdgeToEdge()
    window.decorView.run {
        setOnApplyWindowInsetsListener { _, _ -> insets }
        requestApplyInsets()
    }
}
