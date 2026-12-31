package app.brokoli5191.selkie.ui.cookies

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.Notice
import app.brokoli5191.selkie.ui.component.NoticeKind
import app.brokoli5191.selkie.ui.component.contentMargin
import app.brokoli5191.selkie.ui.theme.curves
import app.brokoli5191.selkie.ui.theme.screen

interface SignInActions {
    /** Leaves without saving anything. */
    fun close()

    fun reload()

    fun tryAgain()

    /** Saves the login and leaves. */
    fun finish()
}

/**
 * The bar around the built-in browser. It says where somebody is about to type a password, because
 * nothing on the page itself can prove that.
 *
 * @param canFinish whether there can be anything to save
 * @param content the page
 */
@Composable
fun SignInScreen(
    page: PageState,
    canFinish: Boolean,
    actions: SignInActions,
    content: @Composable () -> Unit,
) {
    Scaffold(
        topBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.screen)) {
                Bar(page, canFinish, actions)
                LoadingLine(page.progress)
            }
        },
        containerColor = MaterialTheme.colorScheme.screen,
        // This includes the keyboard, so that it does not cover the field for the password.
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            content()
            if (page.problem != null || !page.isVisible) {
                // The browser is still behind it, maybe with an error message of its own.
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.screen) {
                    page.problem?.let { Problem(it, page.address, actions::tryAgain) }
                }
            }
        }
    }
}

@Composable
private fun Bar(page: PageState, canFinish: Boolean, actions: SignInActions) {
    val hasRoom = LocalWindowInfo.current.containerDpSize.width / LocalDensity.current.fontScale
    val isInOneLine = hasRoom >= RoomForOneLine
    TopAppBar(
        title = { if (isInOneLine) Address(page) },
        navigationIcon = {
            IconAction(R.drawable.ic_close, stringResource(R.string.close), actions::close)
        },
        actions = {
            IconAction(
                icon = R.drawable.ic_refresh,
                label = stringResource(R.string.cookies_reload),
                onClick = actions::reload,
                enabled = page.isVisible,
            )
            Button(
                onClick = actions::finish,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.padding(start = 4.dp, end = 12.dp),
                enabled = canFinish,
            ) {
                Text(stringResource(R.string.done))
            }
        },
        windowInsets =
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.screen,
                scrolledContainerColor = MaterialTheme.colorScheme.screen,
            ),
    )
    if (!isInOneLine) {
        Address(page, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
    }
}

/** Where the page comes from. */
@Composable
private fun Address(page: PageState, modifier: Modifier = Modifier) {
    val connection = page.connection
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (connection != null) {
            Icon(
                painterResource(connection.icon),
                contentDescription = stringResource(connection.label),
                modifier = Modifier.padding(end = 6.dp).size(18.dp),
                tint =
                    if (connection == PageConnection.Secure) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.error
                    },
            )
        }
        Text(
            text = page.host,
            modifier = Modifier.semantics { heading() },
            maxLines = 1,
            // The end says to whom the page belongs, everybody can choose the beginning.
            overflow = TextOverflow.StartEllipsis,
            style = MaterialTheme.typography.titleSmall,
        )
    }
}

private val PageConnection.icon: Int
    get() =
        when (this) {
            PageConnection.Secure -> R.drawable.ic_lock
            PageConnection.NotSecure -> R.drawable.ic_warning
        }

private val PageConnection.label: Int
    get() =
        when (this) {
            PageConnection.Secure -> R.string.cookies_connection_secure
            PageConnection.NotSecure -> R.string.cookies_connection_not_secure
        }

/** Always takes its room, so that the page does not jump. */
@Composable
private fun LoadingLine(progress: Float?) {
    val motion = curves
    Box(Modifier.fillMaxWidth().height(3.dp)) {
        AnimatedVisibility(
            visible = progress != null,
            enter = fadeIn(motion.fastEffectsSpec()),
            exit = fadeOut(motion.defaultEffectsSpec()),
        ) {
            val shown by animateFloatAsState(progress ?: 1f, motion.defaultEffectsSpec())
            LinearProgressIndicator(
                progress = { shown },
                modifier = Modifier.fillMaxSize(),
                trackColor = Color.Transparent,
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        }
    }
}

@Composable
private fun Problem(problem: PageProblem, address: String, onTryAgain: () -> Unit) {
    Column(
        Modifier.verticalScroll(rememberScrollState())
            .padding(horizontal = contentMargin(), vertical = 16.dp),
    ) {
        Notice(
            text = stringResource(problem.message),
            icon = problem.icon,
            kind = NoticeKind.Problem,
            // Without an address there is nothing to try.
            action = stringResource(R.string.retry).takeIf { address.isNotEmpty() },
            onAction = onTryAgain,
        )
    }
}

private val PageProblem.icon: Int
    get() =
        when (this) {
            PageProblem.Offline -> R.drawable.ic_wifi_off
            PageProblem.NotSecure -> R.drawable.ic_warning
            else -> R.drawable.ic_error
        }

/** With normal text, on a window that is as narrow as a small phone. */
private val RoomForOneLine = 320.dp
