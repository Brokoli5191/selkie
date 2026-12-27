package app.brokoli5191.selkie.ui

import app.brokoli5191.selkie.settings.SettingStore
import app.brokoli5191.selkie.settings.Settings

/** Settings that are gone when the test is over. */
fun fakeSettings(stored: MutableMap<String, String> = mutableMapOf()): Settings =
    Settings(
        object : SettingStore {
            override fun read(key: String): String? = stored[key]

            override fun write(key: String, value: String?) {
                if (value == null) stored.remove(key) else stored[key] = value
            }
        },
    )
