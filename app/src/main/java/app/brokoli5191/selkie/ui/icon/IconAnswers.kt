package app.brokoli5191.selkie.ui.icon

import androidx.annotation.DrawableRes
import app.brokoli5191.selkie.R

/** What an icon does when somebody taps it. */
internal fun answerOf(@DrawableRes icon: Int): IconAnswer = Answers[icon] ?: Usual

/** Whether it has a movement of its own. */
internal fun hasAnswer(@DrawableRes icon: Int): Boolean = icon in Answers

/** How an icon comes into the place of another one. */
internal fun arrivalOf(@DrawableRes icon: Int): IconAnswer = Arrivals[icon] ?: Arrival

private val Usual =
    IconAnswer(0.6f) {
        val size = 1f - 0.18f * flick()
        drawAll { scale(size, size, Center) }
    }

private val Arrival =
    IconAnswer(0.7f) {
        val size = 0.5f + 0.5f * pop(0f)
        drawAll { scale(size, size, Center) }
    }

private val Answers: Map<Int, IconAnswer> by lazy {
    mapOf(
        R.drawable.ic_alt_route to ArrowIcons.AltRoute,
        R.drawable.ic_archive to ArrowIcons.Archive,
        R.drawable.ic_arrow_back to ArrowIcons.ArrowBack,
        R.drawable.ic_chevron_right to ArrowIcons.ChevronRight,
        R.drawable.ic_download to ArrowIcons.Download,
        R.drawable.ic_history to ArrowIcons.History,
        R.drawable.ic_install_mobile to ArrowIcons.InstallMobile,
        R.drawable.ic_keyboard_arrow_down to ArrowIcons.KeyboardArrowDown,
        R.drawable.ic_login to ArrowIcons.Login,
        R.drawable.ic_open_in_new to ArrowIcons.OpenInNew,
        R.drawable.ic_refresh to ArrowIcons.Refresh,
        R.drawable.ic_restart_alt to ArrowIcons.RestartAlt,
        R.drawable.ic_settings_backup_restore to ArrowIcons.BackupRestore,
        R.drawable.ic_share to ArrowIcons.Share,
        R.drawable.ic_swap_horiz to ArrowIcons.SwapHoriz,
        R.drawable.ic_system_update_alt to ArrowIcons.SystemUpdate,
        R.drawable.ic_update to ArrowIcons.Update,
        R.drawable.ic_bookmark to ThingIcons.Bookmark,
        R.drawable.ic_build to ThingIcons.Build,
        R.drawable.ic_cleaning_services to ThingIcons.CleaningServices,
        R.drawable.ic_coffee to ThingIcons.Coffee,
        R.drawable.ic_content_cut to ThingIcons.ContentCut,
        R.drawable.ic_cookie to ThingIcons.Cookie,
        R.drawable.ic_delete to ThingIcons.Delete,
        R.drawable.ic_experiment to ThingIcons.Experiment,
        R.drawable.ic_folder to ThingIcons.Folder,
        R.drawable.ic_link to ThingIcons.Link,
        R.drawable.ic_lock to ThingIcons.Lock,
        R.drawable.ic_movie to ThingIcons.Movie,
        R.drawable.ic_palette to ThingIcons.Palette,
        R.drawable.ic_search to ThingIcons.Search,
        R.drawable.ic_settings to ThingIcons.Settings,
        R.drawable.ic_add to WritingIcons.Add,
        R.drawable.ic_article to WritingIcons.Article,
        R.drawable.ic_check to WritingIcons.Check,
        R.drawable.ic_checklist to WritingIcons.Checklist,
        R.drawable.ic_close to WritingIcons.Close,
        R.drawable.ic_code to WritingIcons.Code,
        R.drawable.ic_content_copy to WritingIcons.ContentCopy,
        R.drawable.ic_content_paste to WritingIcons.ContentPaste,
        R.drawable.ic_edit to WritingIcons.Edit,
        R.drawable.ic_format_list_numbered to WritingIcons.NumberedList,
        R.drawable.ic_high_quality to WritingIcons.HighQuality,
        R.drawable.ic_label to WritingIcons.Label,
        R.drawable.ic_playlist_play to WritingIcons.PlaylistPlay,
        R.drawable.ic_sort to WritingIcons.Sort,
        R.drawable.ic_subtitles to WritingIcons.Subtitles,
        R.drawable.ic_terminal to WritingIcons.Terminal,
        R.drawable.ic_translate to WritingIcons.Translate,
        R.drawable.ic_animation to SignIcons.Animation,
        R.drawable.ic_error to SignIcons.Error,
        R.drawable.ic_info to SignIcons.Info,
        R.drawable.ic_more_vert to SignIcons.MoreVert,
        R.drawable.ic_play_arrow to SignIcons.PlayArrow,
        R.drawable.ic_select_all to SignIcons.SelectAll,
        R.drawable.ic_stop to SignIcons.Stop,
        R.drawable.ic_tune to SignIcons.Tune,
        R.drawable.ic_visibility to SignIcons.Visibility,
        R.drawable.ic_visibility_off to SignIcons.VisibilityOff,
        R.drawable.ic_warning to SignIcons.Warning,
        R.drawable.ic_wifi_off to SignIcons.WifiOff,
        R.drawable.ic_auto_awesome to SkyIcons.AutoAwesome,
        R.drawable.ic_bolt to SkyIcons.Bolt,
        R.drawable.ic_bug_report to SkyIcons.BugReport,
        R.drawable.ic_contrast to SkyIcons.Contrast,
        R.drawable.ic_dark_mode to SkyIcons.DarkMode,
        R.drawable.ic_image to SkyIcons.Image,
        R.drawable.ic_invert_colors to SkyIcons.InvertColors,
        R.drawable.ic_light_mode to SkyIcons.LightMode,
        R.drawable.ic_public to Globe,
        R.drawable.ic_routine to SkyIcons.Routine,
        R.drawable.ic_wallpaper to SkyIcons.Wallpaper,
        R.drawable.ic_album to DeviceIcons.Album,
        R.drawable.ic_battery_3_bar to DeviceIcons.Battery,
        R.drawable.ic_graphic_eq to DeviceIcons.GraphicEq,
        R.drawable.ic_hard_drive to DeviceIcons.HardDrive,
        R.drawable.ic_lan to DeviceIcons.Lan,
        R.drawable.ic_mic to DeviceIcons.Mic,
        R.drawable.ic_music_note to DeviceIcons.MusicNote,
        R.drawable.ic_notifications to DeviceIcons.Notifications,
        R.drawable.ic_sd_card to DeviceIcons.SdCard,
        R.drawable.ic_signal_cellular_alt to DeviceIcons.SignalCellularAlt,
        R.drawable.ic_speed to DeviceIcons.Speed,
        R.drawable.ic_vibration to DeviceIcons.Vibration,
        R.drawable.ic_wifi to DeviceIcons.Wifi,
        R.drawable.ic_balance to ValueIcons.Balance,
        R.drawable.ic_favorite to ValueIcons.Favorite,
        R.drawable.ic_shield to ValueIcons.Shield,
    )
}

/** Some draw themselves, and an eye opens. All others jump in. */
private val Arrivals: Map<Int, IconAnswer> by lazy {
    mapOf(
        R.drawable.ic_check to WritingIcons.NewCheck,
        R.drawable.ic_visibility to SignIcons.Visibility,
        R.drawable.ic_visibility_off to SignIcons.NewVisibilityOff,
        R.drawable.ic_wifi_off to SignIcons.NewWifiOff,
    )
}
