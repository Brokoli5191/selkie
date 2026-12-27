package app.brokoli5191.selkie.settings

object Behavior : SettingGroup() {
    /** Whether a shared link opens the sheet. Otherwise it is downloaded at once. */
    val AskFirst = switch("ask_first", true)
    /** Whether the sheet asks the website for a title and a picture. */
    val Preview = switch("preview", true)
    val Notifications = switch("notifications", true)

    /** Leaves no trace in the history. */
    val Incognito = switch("incognito", false)
    /** Downloads nothing twice, not even if the file was deleted. */
    val Archive = switch("download_archive", false)
    /** Lets yt-dlp say more in the log. */
    val Verbose = switch("verbose", false)

    /** Whether commands can be started from the sheet. */
    val Commands = switch("commands", false)
    /** The ID of the template that was used last. */
    val Template = number("command_template", 0)
}
