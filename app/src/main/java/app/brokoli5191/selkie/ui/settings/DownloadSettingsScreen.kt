package app.brokoli5191.selkie.ui.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Extras
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.ConnectedChoiceRow
import app.brokoli5191.selkie.ui.component.MultiChoiceDialog
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.SwitchRow
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.heading

/**
 * What Android lets Selkie do at the moment.
 *
 * @param background whether downloads go on for as long as they need
 */
data class AllowedByAndroid(val notifications: Boolean, val background: Boolean)

interface DownloadSettingsActions {
    fun back()

    /** Asks Android, or leads to the place where the user can change it. */
    fun allowNotifications()

    fun openBackgroundLimits()

    fun openArchive()
}

/** @param onAddTile offers the tile for the quick settings, or null if Android cannot do that */
@Composable
fun DownloadSettingsScreen(
    settings: Settings,
    allowed: AllowedByAndroid,
    actions: DownloadSettingsActions,
    onAddTile: (() -> Unit)?,
    snackbars: SnackbarHostState,
) {
    Screen(
        title = stringResource(R.string.downloads_title),
        onBack = actions::back,
        snackbars = snackbars,
    ) {
        group {
            row(key = "shared links") { SharedLinkRow(settings) }
            row(key = Behavior.Preview.key) {
                SwitchRow(
                    title = stringResource(R.string.look_up_first),
                    icon = R.drawable.ic_search,
                    checked = settings[Behavior.Preview],
                    onCheckedChange = { settings[Behavior.Preview] = it },
                )
            }
            if (onAddTile != null) {
                row(key = "tile add") {
                    ActionRow(
                        title = stringResource(R.string.tile_add),
                        icon = R.drawable.ic_add,
                        text = stringResource(R.string.tile_add_desc),
                        onClick = onAddTile,
                    )
                }
            }
        }
        heading(R.string.while_downloading)
        group {
            row(key = "notifications") {
                NotificationsRow(settings, allowed.notifications, actions)
            }
            row(key = "work in background") {
                ActionRow(
                    title = stringResource(R.string.work_in_background),
                    icon = R.drawable.ic_battery_3_bar,
                    text =
                        stringResource(
                            if (allowed.background) R.string.allowed
                            else R.string.work_in_background_limited,
                        ),
                    onClick = actions::openBackgroundLimits,
                )
            }
        }
        heading(R.string.downloads_extras)
        group {
            row(key = Extras.SaveThumbnail.key) {
                SwitchRow(
                    title = stringResource(R.string.create_thumbnail),
                    icon = R.drawable.ic_image,
                    text = stringResource(R.string.create_thumbnail_desc),
                    checked = settings[Extras.SaveThumbnail],
                    onCheckedChange = { settings[Extras.SaveThumbnail] = it },
                )
            }
            row(key = Extras.SponsorBlock.key) {
                SwitchRow(
                    title = stringResource(R.string.sponsorblock),
                    icon = R.drawable.ic_content_cut,
                    text = stringResource(R.string.sponsorblock_explained),
                    checked = settings[Extras.SponsorBlock],
                    onCheckedChange = { settings[Extras.SponsorBlock] = it },
                )
            }
            row(key = "sponsor categories") { SponsorCategoriesRow(settings) }
        }
        heading(R.string.what_selkie_remembers)
        group {
            row(key = Behavior.Incognito.key) {
                SwitchRow(
                    title = stringResource(R.string.private_mode),
                    icon = R.drawable.ic_visibility_off,
                    text = stringResource(R.string.incognito_desc),
                    checked = settings[Behavior.Incognito],
                    onCheckedChange = { settings[Behavior.Incognito] = it },
                )
            }
            row(key = Behavior.Archive.key) {
                val isIncognito = settings[Behavior.Incognito]
                SwitchRow(
                    title = stringResource(R.string.nothing_twice),
                    icon = R.drawable.ic_content_copy,
                    text =
                        stringResource(
                            if (isIncognito) R.string.nothing_twice_incognito
                            else R.string.nothing_twice_desc,
                        ),
                    checked = settings[Behavior.Archive],
                    onCheckedChange = { settings[Behavior.Archive] = it },
                    enabled = !isIncognito,
                )
            }
            row(key = "archive title") {
                ActionRow(
                    title = stringResource(R.string.archive_title),
                    icon = R.drawable.ic_archive,
                    onClick = actions::openArchive,
                )
            }
        }
    }
}

@Composable
private fun RowPlace.SharedLinkRow(settings: Settings) {
    ConnectedChoiceRow(
        title = stringResource(R.string.share_behavior),
        icon = R.drawable.ic_share,
        options = listOf(true, false),
        selected = settings[Behavior.AskFirst],
        onSelect = { settings[Behavior.AskFirst] = it },
        label = { asksFirst ->
            stringResource(if (asksFirst) R.string.share_ask else R.string.share_at_once)
        },
    )
}

/** The switch is on only if Android agrees, because otherwise there are no notifications. */
@Composable
private fun RowPlace.NotificationsRow(
    settings: Settings,
    isAllowed: Boolean,
    actions: DownloadSettingsActions,
) {
    val isWanted = settings[Behavior.Notifications]
    SwitchRow(
        title = stringResource(R.string.downloads_notifications),
        icon = R.drawable.ic_notifications,
        text =
            stringResource(
                if (isWanted && !isAllowed) R.string.not_allowed
                else R.string.downloads_notifications_desc,
            ),
        checked = isWanted && isAllowed,
        onCheckedChange = { isOn ->
            settings[Behavior.Notifications] = isOn
            if (isOn && !isAllowed) actions.allowNotifications()
        },
    )
}

@Composable
private fun RowPlace.SponsorCategoriesRow(settings: Settings) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    val isOn = settings[Extras.SponsorBlock]
    val choice = SponsorChoice.of(settings[Extras.SponsorCategories])
    ActionRow(
        title = stringResource(R.string.sponsor_categories),
        icon = R.drawable.ic_tune,
        text = if (isOn) choice.summary() else null,
        onClick = { isOpen = true },
        enabled = isOn,
    )
    if (isOpen) {
        MultiChoiceDialog(
            title = stringResource(R.string.sponsor_categories),
            options = SponsorCategory.entries,
            selected = choice.categories,
            onConfirm = settings::cutOut,
            label = { stringResource(it.label) },
            explanation = { category -> category.explanation?.let { stringResource(it) } },
            onDismiss = { isOpen = false },
        )
    }
}

/** A text that somebody has written stays as it is until the choice becomes another one. */
private fun Settings.cutOut(categories: Set<SponsorCategory>) {
    val before = SponsorChoice.of(this[Extras.SponsorCategories])
    val after = before.copy(categories = categories)
    if (after == before) return
    val text = after.toText()
    // SponsorBlock without anything to cut out is the same as no SponsorBlock.
    if (text.isEmpty()) this[Extras.SponsorBlock] = false
    this[Extras.SponsorCategories] = text.ifEmpty { Extras.SponsorCategories.default }
}
