package app.brokoli5191.selkie.ui.command

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.SnackbarHostState
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.OptionShortcut
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.nobody
import org.junit.Test

class CommandScreenshots(look: Look) : ScreenshotTest(look) {
    private val lecture =
        CommandTemplate(
            id = 2,
            name = "Lecture with chapters",
            template =
                "-f \"bv*[height<=720]+ba/b\"\n--embed-chapters --embed-subs --sub-langs en,de\n" +
                    "-o \"%(playlist_index)02d %(title)s.%(ext)s\"",
        )
    private val templates =
        listOf(
            lecture,
            CommandTemplate(3, "Newest five of a channel", "--playlist-end 5 --no-mtime"),
            CommandTemplate(1, "Sound as WAV", "--extract-audio --audio-format wav"),
        )
    private val shortcuts =
        listOf("--embed-metadata", "--no-mtime", "-o \"%(title)s.%(ext)s\"").map {
            OptionShortcut(option = it)
        }

    private fun commands(
        name: String,
        settings: Settings = fakeSettings().also { it[Behavior.Commands] = true },
        state: CommandsState = CommandsState(templates, shortcuts),
        selected: Set<Int> = emptySet(),
    ) =
        photograph("command/$name") {
            CommandsScreen(settings, state, selected, nobody(), SnackbarHostState())
        }

    @Test fun off() = commands("off", settings = fakeSettings())

    @Test fun templates() = commands("templates")

    @Test fun selection() = commands("selection", selected = setOf(1, 3))

    @Test fun empty() = commands("empty", state = CommandsState(emptyList(), emptyList()))

    private fun editor(
        name: String,
        saved: CommandTemplate,
        command: String = saved.template,
        isChecked: Boolean = false,
    ) {
        val draft = TemplateDraft(saved, TextFieldState(saved.name), TextFieldState(command))
        if (isChecked) draft.check()
        photograph("command/$name") {
            TemplateScreen(
                draft = draft,
                shortcuts = shortcuts.map(OptionShortcut::option),
                actions = nobody(),
                snackbars = SnackbarHostState(),
            )
        }
    }

    @Test fun editor() = editor("editor", lecture)

    @Test
    fun editorWithProblems() =
        editor(
            name = "editor_problems",
            saved = CommandTemplate(0, "", ""),
            command = "-x -o \"%(title)s.%(ext)s\n--no-mtime",
            isChecked = true,
        )
}
