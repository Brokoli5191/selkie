package app.brokoli5191.selkie.ui.update

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.ButtonPair
import app.brokoli5191.selkie.ui.component.ChangingText
import app.brokoli5191.selkie.ui.component.DownloadProgress
import app.brokoli5191.selkie.ui.component.Emblem
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.PairedAction
import app.brokoli5191.selkie.ui.component.RollingNumber
import app.brokoli5191.selkie.ui.component.isNarrow
import app.brokoli5191.selkie.ui.component.paced
import app.brokoli5191.selkie.ui.icon.LivelyIcon
import app.brokoli5191.selkie.ui.text.percentText
import app.brokoli5191.selkie.ui.text.sizeText
import app.brokoli5191.selkie.ui.theme.CardGap
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.curves
import app.brokoli5191.selkie.update.AppUpdates.Apk

/** What somebody can do about a new version of Selkie. */
interface AppUpdateActions {
    /** After that nobody hears about this version any more. */
    fun skipApp()

    fun downloadApp()

    fun cancelDownload()

    fun installApp()

    /** Opens the page of Android on which the user can let Selkie install apps. */
    fun allowInstalling()
}

/**
 * A new version of Selkie, and the two ways to answer it.
 *
 * @param canInstall whether Android lets Selkie install apps
 * @param isMain whether the page is about this. Anywhere else the card is quieter than the main
 *   action
 * @param onNews leads to what is new, unless that is in view as well
 */
@Composable
fun UpdateCard(
    app: AppUpdateState,
    offer: AppStatus.Outdated,
    canInstall: Boolean,
    actions: AppUpdateActions,
    modifier: Modifier = Modifier,
    isMain: Boolean = false,
    onNews: (() -> Unit)? = null,
) {
    val step = stepOf(offer.apk, canInstall)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = SelkieShapes.Card,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Column {
            Head(title = title(offer, step), text = text(app, offer, step), onNews = onNews)
            val motion = curves
            val height = LocalMotion.current.rearranging<IntSize>()
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    fadeIn(motion.defaultEffectsSpec())
                        .togetherWith(fadeOut(motion.fastEffectsSpec()))
                        .using(SizeTransform(clip = false) { _, _ -> height })
                },
                contentKey = { it is Step.Loading },
            ) {
                when (it) {
                    is Step.Loading ->
                        LoadingApk(it.percent / 100f, isMain, actions::cancelDownload)
                    is Step.Choice ->
                        ButtonPair(
                            quiet =
                                PairedAction(
                                    stringResource(R.string.skip),
                                    onClick = actions::skipApp,
                                ),
                            strong = it.action(actions),
                            modifier = Modifier.padding(CardGap),
                            isMain = isMain,
                        )
                }
            }
        }
    }
}

/** Where the user is on the way to the new version. */
private sealed interface Step {
    data class Loading(val percent: Int) : Step

    /** Something that only happens if the user wants it. */
    enum class Choice : Step {
        Download,
        Install,
        /** Android has to let Selkie do that first. */
        Allow,
    }
}

private fun stepOf(apk: Apk, canInstall: Boolean): Step =
    when (apk) {
        Apk.Missing,
        is Apk.Failed -> Step.Choice.Download
        is Apk.Loading -> Step.Loading(apk.percent)
        Apk.Ready -> if (canInstall) Step.Choice.Install else Step.Choice.Allow
    }

@Composable
@ReadOnlyComposable
private fun Step.Choice.action(actions: AppUpdateActions): PairedAction =
    when (this) {
        Step.Choice.Download ->
            PairedAction(
                text = stringResource(R.string.download),
                icon = R.drawable.ic_download,
                onClick = actions::downloadApp,
            )
        Step.Choice.Install ->
            PairedAction(
                text = stringResource(R.string.install),
                icon = R.drawable.ic_install_mobile,
                onClick = actions::installApp,
            )
        Step.Choice.Allow ->
            PairedAction(
                text = stringResource(R.string.open_settings),
                onClick = actions::allowInstalling,
            )
    }

@Composable
@ReadOnlyComposable
private fun title(offer: AppStatus.Outdated, step: Step): String {
    val version = offer.update.version.toString()
    return when (step) {
        is Step.Loading -> stringResource(R.string.app_update_loading, version)
        Step.Choice.Allow -> stringResource(R.string.app_update_not_allowed)
        Step.Choice.Install -> stringResource(R.string.app_update_ready, version)
        Step.Choice.Download ->
            stringResource(
                if (offer.apk is Apk.Failed) R.string.app_update_not_downloaded
                else R.string.app_update_out,
                version,
            )
    }
}

@Composable
@ReadOnlyComposable
private fun text(app: AppUpdateState, offer: AppStatus.Outdated, step: Step): String {
    val apk = offer.apk
    return when {
        apk is Apk.Failed -> apk.problem.text(GITHUB)
        step == Step.Choice.Allow -> stringResource(R.string.app_update_not_allowed_desc)
        step != Step.Choice.Install -> {
            val size = sizeText(offer.update.asset.size)
            stringResource(R.string.app_update_out_desc, size, app.version)
        }
        app.isDownloading -> stringResource(R.string.app_update_stops_downloads)
        else -> stringResource(R.string.app_update_installed, app.version)
    }
}

/** The face of Selkie and what there is to say. A screen reader says it as well if it changes. */
@Composable
private fun Head(title: String, text: String, onNews: (() -> Unit)?) {
    val news = stringResource(R.string.app_update_whats_new)
    val interactions = remember { MutableInteractionSource() }
    val click =
        if (onNews == null) Modifier
        else
            Modifier.clip(SelkieShapes.InCard)
                .clickable(
                    interactionSource = interactions,
                    indication = ripple(),
                    onClickLabel = news,
                    role = Role.Button,
                    onClick = onNews,
                )
    Row(
        modifier =
            Modifier.padding(start = CardGap, top = CardGap, end = CardGap)
                .then(click)
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                }
                .padding(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!isNarrow) Emblem(Modifier.size(52.dp))
        Column(Modifier.weight(1f)) {
            ChangingText(title, style = MaterialTheme.typography.titleLargeEmphasized)
            ChangingText(
                text = text,
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (onNews != null) LivelyIcon(R.drawable.ic_chevron_right, interactions)
    }
}

@Composable
private fun LoadingApk(fraction: Float, isMain: Boolean, onCancel: () -> Unit) {
    val style =
        if (isMain) MaterialTheme.typography.displaySmallEmphasized
        else MaterialTheme.typography.headlineSmall
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RollingNumber(percentText(paced(fraction)), Modifier.weight(1f), style = style)
            IconAction(
                icon = R.drawable.ic_close,
                label = stringResource(R.string.cancel),
                onClick = onCancel,
                modifier = Modifier.offset(x = 12.dp),
            )
        }
        DownloadProgress(fraction, isRunning = true, Modifier.padding(top = 8.dp))
    }
}
