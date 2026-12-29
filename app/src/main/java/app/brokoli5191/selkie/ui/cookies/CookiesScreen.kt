package app.brokoli5191.selkie.ui.cookies

import android.text.format.DateUtils
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.cookies.Website
import app.brokoli5191.selkie.cookies.findWebAddress
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.CardDialog
import app.brokoli5191.selkie.ui.component.ConfirmDialog
import app.brokoli5191.selkie.ui.component.EmptyState
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.MainButton
import app.brokoli5191.selkie.ui.component.Notice
import app.brokoli5191.selkie.ui.component.NoticeKind
import app.brokoli5191.selkie.ui.component.PairedAction
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.SwitchRow
import app.brokoli5191.selkie.ui.component.TextInput
import app.brokoli5191.selkie.ui.component.TextRow
import app.brokoli5191.selkie.ui.component.animatedItem
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.heading

interface CookiesActions {
    fun back()

    /** Asks for an address and opens it. */
    fun signIn()

    fun open(website: Website)

    fun sendUserAgent(isOn: Boolean)

    /** Takes over the logins from the file of another browser. */
    fun loadFile()

    // These ask first.
    fun remove(website: Website)

    fun removeAll()

    fun saveFile()
}

/** @param state null until the cookies have been read */
@Composable
fun CookiesScreen(
    settings: Settings,
    state: CookiesState?,
    actions: CookiesActions,
    snackbars: SnackbarHostState = remember { SnackbarHostState() },
) {
    val websites = state?.websites.orEmpty()
    Screen(
        title = stringResource(R.string.logins),
        onBack = actions::back,
        subtitle = if (websites.isEmpty()) null else stringResource(R.string.network_cookies_desc),
        mainAction =
            if (state?.hasBrowser == true) {
                {
                    MainButton(
                        text = stringResource(R.string.cookies_sign_in),
                        onClick = actions::signIn,
                        icon = R.drawable.ic_login,
                    )
                }
            } else {
                null
            },
        snackbars = snackbars,
    ) {
        if (state == null) return@Screen
        if (!state.hasBrowser && websites.isNotEmpty()) {
            item(key = "no browser") {
                Notice(
                    text = stringResource(R.string.cookies_no_browser),
                    icon = R.drawable.ic_error,
                    modifier = animatedItem().padding(bottom = 20.dp),
                    kind = NoticeKind.Problem,
                )
            }
        }
        if (websites.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    icon = if (state.hasBrowser) R.drawable.ic_cookie else R.drawable.ic_public,
                    text =
                        stringResource(
                            if (state.hasBrowser) R.string.cookies_empty
                            else R.string.cookies_no_browser,
                        ),
                    modifier = animatedItem(),
                    title = stringResource(R.string.cookies_empty_title),
                )
            }
        }
        // What is on has an effect even if there is no website any more.
        if (websites.isNotEmpty() || settings[Connection.Cookies]) {
            group {
                row("use cookies") {
                    SwitchRow(
                        title = stringResource(R.string.use_logins),
                        icon = R.drawable.ic_cookie,
                        checked = settings[Connection.Cookies],
                        onCheckedChange = { settings[Connection.Cookies] = it },
                        text = stringResource(R.string.cookies_use_desc),
                    )
                }
            }
        }
        if (websites.isNotEmpty()) {
            heading(R.string.cookies_websites)
            websites(websites, actions)
        }
        if (websites.isNotEmpty() || settings[Connection.SendUserAgent]) {
            userAgent(settings, actions)
        }
        // Only the browser can take the logins from a file.
        if (state.hasBrowser || websites.isNotEmpty()) files(state, actions)
    }
}

private fun LazyListScope.files(state: CookiesState, actions: CookiesActions) = group {
    if (state.hasBrowser) {
        row("load file") {
            ActionRow(
                title = stringResource(R.string.cookies_load_file),
                icon = R.drawable.ic_folder,
                onClick = actions::loadFile,
                text = stringResource(R.string.cookies_load_file_desc),
            )
        }
    }
    if (state.websites.isNotEmpty()) {
        row("save file") {
            ActionRow(
                title = stringResource(R.string.cookies_save_file),
                icon = R.drawable.ic_archive,
                onClick = actions::saveFile,
                text =
                    stringResource(
                        if (state.hasCookies) R.string.cookies_save_file_desc
                        else R.string.cookies_nothing_to_save,
                    ),
                enabled = state.hasCookies,
            )
        }
        row("remove all") {
            ActionRow(
                title = stringResource(R.string.cookies_remove_all),
                icon = R.drawable.ic_delete,
                onClick = actions::removeAll,
            )
        }
    }
}

private fun LazyListScope.websites(websites: List<Website>, actions: CookiesActions) = group {
    rows(websites, key = { it.name }) { website ->
        ActionRow(
            title = website.name,
            icon = R.drawable.ic_public,
            onClick = { actions.open(website) },
            text = website.summary(),
        ) {
            IconAction(
                icon = R.drawable.ic_delete,
                label = stringResource(R.string.cookies_remove_website, website.name),
                onClick = { actions.remove(website) },
            )
        }
    }
}

private fun LazyListScope.userAgent(settings: Settings, actions: CookiesActions) = group {
    val isOn = settings[Connection.SendUserAgent]
    row("as browser") {
        SwitchRow(
            title = stringResource(R.string.cookies_as_browser),
            icon = R.drawable.ic_label,
            checked = isOn,
            onCheckedChange = actions::sendUserAgent,
            text = stringResource(R.string.cookies_as_browser_desc),
        )
    }
    val userAgent = settings[Connection.UserAgent]
    if (isOn && userAgent.isNotEmpty()) {
        row("user agent") {
            TextRow(
                title = stringResource(R.string.cookies_user_agent),
                text = userAgent,
                icon = R.drawable.ic_article,
            )
        }
    }
}

@Composable
private fun Website.summary(): String {
    if (cookieCount == 0) return stringResource(R.string.cookies_signed_out)
    val cookies = pluralStringResource(R.plurals.cookies_count, cookieCount, cookieCount)
    if (lastVisit == null) return cookies
    return stringResource(R.string.cookies_last_visit, cookies, dateText(lastVisit))
}

/** For example "Dec 14, 2026". */
@Composable
private fun dateText(time: Long): String =
    DateUtils.formatDateTime(
        LocalContext.current,
        time,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_ABBREV_MONTH,
    )

/**
 * Asks where to sign in.
 *
 * @param onPaste returns what is in the clipboard. Android tells the user about it.
 */
@Composable
fun AddressDialog(onOpen: (String) -> Unit, onDismiss: () -> Unit, onPaste: () -> String?) {
    val field = rememberTextFieldState()
    val text = field.text.toString()
    // Nobody wants to read that something is wrong before it is finished.
    var refused by rememberSaveable { mutableStateOf<String?>(null) }
    fun open() {
        val address = findWebAddress(text)
        if (address == null) {
            refused = text
        } else {
            onDismiss()
            onOpen(address)
        }
    }
    val focus = remember { FocusRequester() }
    CardDialog(
        title = stringResource(R.string.cookies_sign_in),
        onDismiss = onDismiss,
        confirm =
            PairedAction(
                text = stringResource(R.string.open),
                onClick = ::open,
                isEnabled = text.isNotBlank(),
            ),
    ) {
        TextInput(
            state = field,
            modifier = Modifier.focusRequester(focus),
            label = stringResource(R.string.cookies_address),
            hint = stringResource(R.string.cookies_address_example),
            problem = stringResource(R.string.cookies_not_an_address).takeIf { text == refused },
            trailing = {
                IconAction(
                    icon = R.drawable.ic_content_paste,
                    label = stringResource(R.string.paste),
                    onClick = {
                        onPaste()?.let {
                            field.setTextAndPlaceCursorAtEnd(findWebAddress(it) ?: it.trim())
                        }
                    },
                )
            },
            keyboardOptions =
                KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            onKeyboardAction = { if (text.isNotBlank()) open() },
        )
    }
    LaunchedEffect(focus) { focus.requestFocus() }
}

/** @param isLast whether there is no other website, then nothing at all stays in the browser */
@Composable
fun RemoveWebsiteDialog(
    website: String,
    isLast: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    ConfirmDialog(
        title = stringResource(R.string.cookies_remove_website_title, website),
        text =
            stringResource(
                if (isLast) R.string.cookies_remove_last_text else R.string.cookies_remove_text,
            ),
        action = stringResource(R.string.remove),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        isDestructive = true,
    )
}

@Composable
fun RemoveAllDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ConfirmDialog(
        title = stringResource(R.string.cookies_remove_all_title),
        text = stringResource(R.string.cookies_remove_all_text),
        action = stringResource(R.string.remove),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        isDestructive = true,
    )
}

@Composable
fun SaveFileDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ConfirmDialog(
        title = stringResource(R.string.cookies_save_title),
        text = stringResource(R.string.cookies_save_text),
        action = stringResource(R.string.save),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}
