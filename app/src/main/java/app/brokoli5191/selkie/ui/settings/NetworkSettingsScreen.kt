package app.brokoli5191.selkie.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.withoutSecrets
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.canUseAria2c
import app.brokoli5191.selkie.settings.usesAria2c
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.CardDialog
import app.brokoli5191.selkie.ui.component.ConnectedChoice
import app.brokoli5191.selkie.ui.component.PairedAction
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.SliderRow
import app.brokoli5191.selkie.ui.component.SwitchRow
import app.brokoli5191.selkie.ui.component.TextDialog
import app.brokoli5191.selkie.ui.component.TextInput
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.heading
import app.brokoli5191.selkie.ui.text.numberText
import java.util.Locale

/**
 * @param onCookies null leaves out the way to the logins
 * @param onProxyChosen is called when a proxy will be used from now on, or another one
 */
@Composable
fun NetworkSettingsScreen(
    settings: Settings,
    onBack: () -> Unit,
    onCookies: (() -> Unit)?,
    onProxyChosen: () -> Unit,
) {
    var showsProxyDialog by rememberSaveable { mutableStateOf(false) }
    Screen(title = stringResource(R.string.network), onBack = onBack) {
        group {
            row(key = Connection.MobileData.key) {
                SwitchRow(
                    title = stringResource(R.string.use_mobile_data),
                    icon = R.drawable.ic_signal_cellular_alt,
                    text = stringResource(R.string.network_mobile_data_desc),
                    checked = settings[Connection.MobileData],
                    onCheckedChange = { settings[Connection.MobileData] = it },
                )
            }
        }
        heading(R.string.network_speed)
        group {
            row(key = "parts") { PartsRow(settings) }
            row(key = "aria2c") { Aria2cRow(settings) }
            row(key = "speed limit") { SpeedLimitRow(settings) }
        }
        heading(R.string.network_connection)
        group {
            row(key = Connection.UseProxy.key) {
                SwitchRow(
                    title = stringResource(R.string.proxy),
                    icon = R.drawable.ic_alt_route,
                    text = stringResource(R.string.proxy_explained),
                    checked = settings[Connection.UseProxy],
                    onCheckedChange = { isOn ->
                        // Without an address there is nothing to turn on yet.
                        if (isOn && settings[Connection.Proxy].isBlank()) {
                            showsProxyDialog = true
                        } else {
                            settings[Connection.UseProxy] = isOn
                            if (isOn) onProxyChosen()
                        }
                    },
                )
            }
            row(key = "proxy address") {
                ProxyAddressRow(settings, onClick = { showsProxyDialog = true })
            }
            row(key = Connection.ForceIpv4.key) {
                SwitchRow(
                    title = stringResource(R.string.network_ipv4),
                    icon = R.drawable.ic_lan,
                    text = stringResource(R.string.network_ipv4_desc),
                    checked = settings[Connection.ForceIpv4],
                    onCheckedChange = { settings[Connection.ForceIpv4] = it },
                )
            }
            if (onCookies != null) {
                row(key = "logins") {
                    ActionRow(
                        title = stringResource(R.string.logins),
                        icon = R.drawable.ic_cookie,
                        text = stringResource(R.string.network_cookies_desc),
                        onClick = onCookies,
                    )
                }
            }
        }
    }
    if (showsProxyDialog) {
        ProxyDialog(
            stored = settings[Connection.Proxy],
            onConfirm = {
                settings[Connection.Proxy] = it
                settings[Connection.UseProxy] = it.isNotEmpty()
                if (it.isNotEmpty()) onProxyChosen()
            },
            onDismiss = { showsProxyDialog = false },
        )
    }
}

@Composable
private fun RowPlace.PartsRow(settings: Settings) {
    val isLimited = settings[Connection.LimitRate]
    SliderRow(
        title = stringResource(R.string.network_parts),
        icon = R.drawable.ic_download,
        text =
            stringResource(
                when {
                    isLimited -> R.string.network_parts_limited
                    settings.usesAria2c -> R.string.network_parts_beside_aria2c
                    else -> R.string.network_parts_desc
                },
            ),
        value = settings[Connection.Fragments],
        onValueChange = { settings[Connection.Fragments] = it },
        range = 1..32,
        label = { numberText(it) },
        enabled = !isLimited,
    )
}

@Composable
private fun RowPlace.Aria2cRow(settings: Settings) {
    val isPossible = settings.canUseAria2c
    SwitchRow(
        title = stringResource(R.string.network_aria2c),
        icon = R.drawable.ic_bolt,
        text =
            stringResource(
                if (isPossible) R.string.network_aria2c_desc else R.string.network_aria2c_socks,
            ),
        checked = settings.usesAria2c,
        onCheckedChange = { settings[Connection.Aria2c] = it },
        enabled = isPossible,
    )
}

@Composable
private fun RowPlace.SpeedLimitRow(settings: Settings) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    val limit = settings[Connection.MaxRate].takeIf { settings[Connection.LimitRate] }
    ActionRow(
        title = stringResource(R.string.speed_limit),
        icon = R.drawable.ic_speed,
        text = limit?.let { speedLimitText(it, locale()) } ?: stringResource(R.string.none),
        onClick = { isOpen = true },
    )
    if (isOpen) {
        SpeedLimitDialog(
            limit = limit,
            onConfirm = {
                settings[Connection.LimitRate] = it != null
                if (it != null) settings[Connection.MaxRate] = it
            },
            onDismiss = { isOpen = false },
        )
    }
}

/** @param limit in kilobytes per second, or null for none */
@Composable
private fun SpeedLimitDialog(limit: Int?, onConfirm: (Int?) -> Unit, onDismiss: () -> Unit) {
    var unit by rememberSaveable {
        mutableStateOf(limit?.let(SpeedUnit::fitting) ?: SpeedUnit.Megabytes)
    }
    val locale = locale()
    val field = rememberTextFieldState(limit?.let { unit.format(it, locale) }.orEmpty())
    val entry = SpeedEntry.of(field.text.toString(), unit)
    val problem = entry as? SpeedEntry.Problem
    val focus = remember { FocusRequester() }
    fun confirm() {
        onDismiss()
        onConfirm((entry as? SpeedEntry.Limit)?.kilobytes)
    }
    CardDialog(
        title = stringResource(R.string.speed_limit),
        onDismiss = onDismiss,
        confirm =
            PairedAction(
                text = stringResource(R.string.save),
                onClick = ::confirm,
                isEnabled = problem == null,
            ),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            TextInput(
                state = field,
                modifier = Modifier.focusRequester(focus),
                hint = stringResource(R.string.speed_limit_hint),
                problem = problem?.let { stringResource(it.message) },
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                    ),
                onKeyboardAction = { if (problem == null) confirm() },
            )
            ConnectedChoice(
                options = SpeedUnit.entries,
                selected = unit,
                onSelect = { unit = it },
                label = { stringResource(it.label) },
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
    LaunchedEffect(focus) {
        field.edit { selectAll() }
        focus.requestFocus()
    }
}

@Composable
private fun RowPlace.ProxyAddressRow(settings: Settings, onClick: () -> Unit) {
    val isOn = settings[Connection.UseProxy]
    ActionRow(
        title = stringResource(R.string.proxy_address),
        icon = R.drawable.ic_edit,
        text =
            if (isOn) {
                settings[Connection.Proxy].withoutSecrets().ifEmpty {
                    stringResource(R.string.proxy_address_none)
                }
            } else {
                null
            },
        onClick = onClick,
        enabled = isOn,
    )
}

/**
 * Whoever looks over the shoulder shall not read a password, so there are stars in its place.
 *
 * @param onConfirm gets a text that yt-dlp understands, or an empty one
 */
@Composable
private fun ProxyDialog(stored: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    val shown = stored.withoutSecrets()
    TextDialog(
        title = stringResource(R.string.proxy_address),
        value = shown,
        onConfirm = { onConfirm(it.trim().withLoginOf(stored).withSafeLogin()) },
        onDismiss = onDismiss,
        hint =
            stringResource(
                if (shown == stored) R.string.proxy_hint else R.string.proxy_hint_login,
            ),
        keyboardType = KeyboardType.Uri,
        problemOf = { text ->
            if (text.isBlank()) null
            else ProxyProblem.of(text.withLoginOf(stored))?.let { stringResource(it.message) }
        },
    )
}

@Composable @ReadOnlyComposable private fun locale(): Locale = LocalConfiguration.current.locales[0]
