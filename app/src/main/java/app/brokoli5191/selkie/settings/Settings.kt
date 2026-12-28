package app.brokoli5191.selkie.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.tencent.mmkv.MMKV
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** One thing the user can set. Everything is kept as text, so a backup can hold it as well. */
class Setting<T>(
    val key: String,
    private val usual: () -> T,
    private val parse: (String) -> T?,
    private val format: (T) -> String = { it.toString() },
) {
    /** Counts until the user chooses something, and when the stored text makes no sense. */
    val default: T
        get() = usual()

    fun read(text: String?): T = text?.let(parse) ?: default

    fun write(value: T): String = format(value)

    /** Whether [text] is a value that this setting can have. */
    fun accepts(text: String): Boolean = parse(text) != null
}

/** Settings that belong together. Every one that is declared here is also in [all]. */
abstract class SettingGroup {
    private val declared = mutableListOf<Setting<*>>()

    val all: List<Setting<*>>
        get() = declared

    protected fun switch(key: String, default: Boolean): Setting<Boolean> =
        add(Setting(key, { default }, parse = String::toBooleanStrictOrNull))

    protected fun number(
        key: String,
        default: Int,
        range: IntRange = Int.MIN_VALUE..Int.MAX_VALUE,
    ): Setting<Int> =
        add(
            Setting(
                key,
                { default },
                parse = { text -> text.toIntOrNull()?.takeIf { it in range } },
            ),
        )

    protected fun text(key: String, default: String = ""): Setting<String> = text(key) { default }

    /** @param default for one that can change while Selkie is running */
    protected fun text(key: String, default: () -> String): Setting<String> =
        add(Setting(key, default, parse = { it }))

    /** Things without a line break in them, one per line. */
    protected fun list(key: String): Setting<List<String>> =
        add(
            Setting(
                key = key,
                usual = { emptyList() },
                parse = { text -> text.lines().filter(String::isNotEmpty) },
                format = { it.joinToString("\n") },
            ),
        )

    /** Milliseconds since 1970, or 0 if it never happened. */
    protected fun time(key: String): Setting<Long> =
        add(Setting(key, { 0L }, parse = String::toLongOrNull))

    /** One of the values of an enum, kept by its name. */
    protected inline fun <reified T : Enum<T>> choice(key: String, default: T): Setting<T> =
        choice(key, default, enumValues<T>().asList())

    protected fun <T : Enum<T>> choice(key: String, default: T, values: List<T>): Setting<T> =
        add(
            Setting(
                key = key,
                usual = { default },
                parse = { text -> values.find { it.name == text } },
                format = { it.name },
            ),
        )

    private fun <T> add(setting: Setting<T>): Setting<T> {
        check(declared.none { it.key == setting.key }) { "${setting.key} is there already" }
        declared += setting
        return setting
    }
}

/** Where the text of the settings is kept. */
interface SettingStore {
    fun read(key: String): String?

    /** Forgets the setting if [value] is null. */
    fun write(key: String, value: String?)
}

class MmkvSettingStore(private val mmkv: MMKV) : SettingStore {
    override fun read(key: String): String? = mmkv.decodeString(key)

    override fun write(key: String, value: String?) {
        if (value == null) mmkv.removeValueForKey(key) else mmkv.encode(key, value)
    }
}

/**
 * What the user has set: `settings[Appearance.Theme]` reads and `settings[Appearance.Theme] =
 * ThemeMode.Dark` writes. A composable that reads a setting is composed again when it changes.
 */
class Settings(private val store: SettingStore) {
    // Counts the changes, once for composables and once for everybody else.
    private var composedChanges by mutableIntStateOf(0)
    private val changes = MutableStateFlow(0)

    operator fun <T> get(setting: Setting<T>): T {
        composedChanges
        return setting.read(store.read(setting.key))
    }

    operator fun <T> set(setting: Setting<T>, value: T) {
        store.write(setting.key, setting.write(value))
        changed()
    }

    private fun changed() {
        composedChanges++
        changes.update { it + 1 }
    }

    /** The stored texts of those [settings] that somebody has changed, by their keys. */
    fun textsOf(settings: Collection<Setting<*>>): Map<String, String> = buildMap {
        for (setting in settings) store.read(setting.key)?.let { put(setting.key, it) }
    }

    /**
     * Brings all [settings] at once to the state in which somebody else had them.
     *
     * @param texts from [textsOf]. What is missing there gets its usual value again, and so does
     *   what makes no sense.
     */
    fun replace(settings: Collection<Setting<*>>, texts: Map<String, String>) {
        for (setting in settings) store.write(
            setting.key,
            texts[setting.key]?.takeIf(setting::accepts),
        )
        changed()
    }

    /** The setting now and whenever it changes. */
    fun <T> flow(setting: Setting<T>): Flow<T> = changes.map { get(setting) }.distinctUntilChanged()
}
