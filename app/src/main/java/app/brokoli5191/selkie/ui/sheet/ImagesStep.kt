package app.brokoli5191.selkie.ui.sheet

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.Shortage
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.gallery.Post
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.component.AllRow
import app.brokoli5191.selkie.ui.component.CheckRow
import app.brokoli5191.selkie.ui.component.LengthLabel
import app.brokoli5191.selkie.ui.component.MainSplitButton
import app.brokoli5191.selkie.ui.component.MediaPreview
import app.brokoli5191.selkie.ui.component.RowGroup
import app.brokoli5191.selkie.ui.component.goToEnd
import app.brokoli5191.selkie.ui.component.hiddenEnds
import app.brokoli5191.selkie.ui.component.inCornerOf
import app.brokoli5191.selkie.ui.component.isLow
import app.brokoli5191.selkie.ui.component.roundEnds
import app.brokoli5191.selkie.ui.component.springy
import app.brokoli5191.selkie.ui.icon.LivelyIcon
import app.brokoli5191.selkie.ui.text.lengthText
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.curves
import app.brokoli5191.selkie.ui.theme.sheet
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest

/**
 * Shows everything that is in a post and asks what of it somebody wants.
 *
 * @param savedFile from an earlier download of the same
 * @param shortage what there is not enough room for
 */
@Composable
internal fun ImagesStep(
    answer: Answer.Images,
    savedFile: String?,
    settings: Settings,
    isStorageClosed: Boolean,
    actions: SheetActions,
    modifier: Modifier = Modifier,
    obstacle: TaskState.Reason? = null,
    canAskAgain: Boolean = false,
    shortage: Shortage? = null,
) {
    var showsMore by rememberSaveable { mutableStateOf(false) }
    // It is not saved, because whoever turns the phone wants to stay where they are.
    var follows by remember { mutableStateOf(false) }
    val grid = rememberLazyGridState()
    val motion = LocalMotion.current
    LaunchedEffect(follows) { if (follows) grid.goToEnd(motion) }
    // Above the images the notices could move them away from the finger that chooses them. But
    // beside them there is no place for anything where there is little height.
    val areNoticesAbove = isLow
    LaunchedEffect(isStorageClosed) {
        if (isStorageClosed && areNoticesAbove) grid.scrollToItem(0)
    }
    val notices =
        @Composable {
            StartNotice(isStorageClosed, canAskAgain, obstacle, actions)
            SpaceNotice(shortage, actions)
            SavedHint(savedFile, actions::open, Modifier.padding(bottom = 16.dp))
        }
    val title = answer.post.toMediaInfo().title
    SheetFrame(
        button = {
            Column {
                if (!areNoticesAbove) notices()
                DownloadButton(
                    answer = answer,
                    isSaved = savedFile != null,
                    showsMore = showsMore,
                    onShowMore = {
                        showsMore = it
                        follows = it
                    },
                    actions = actions,
                )
            }
        },
        // It takes the place of the link, and a screen reader says so.
        modifier = modifier.semantics { paneTitle = title },
    ) { place ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 100.dp),
            modifier = place.roundEnds(grid.hiddenEnds, MaterialTheme.colorScheme.sheet),
            state = grid,
            horizontalArrangement = Arrangement.spacedBy(TileGap),
            verticalArrangement = Arrangement.spacedBy(TileGap),
        ) {
            // It is there from the beginning, so the grid stays where it is when a notice comes in.
            if (areNoticesAbove) wideItem("notices") { Column { notices() } }
            val only = answer.post.parts.singleOrNull()
            if (only != null) wideItem("header") { OnlyPart(answer.post, only) }
            else parts(answer, actions)
            if (showsMore) {
                wideItem("more") {
                    RowGroup(Modifier.padding(top = 12.dp)) { linkRows(settings, actions) }
                }
            }
        }
    }
}

/** As wide as the sheet. */
private fun LazyGridScope.wideItem(key: String, content: @Composable () -> Unit) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = key) { content() }
}

@Composable
private fun OnlyPart(post: Post, part: PostPart) {
    val ratio =
        if (part.width == null || part.height == null || part.height <= 0) 1f
        else part.width.toFloat() / part.height
    MediaHeader(
        info = post.toMediaInfo(),
        type = part.type,
        // A picture that is higher than wide would leave no place for anything else.
        ratio = ratio.coerceIn(1f, 16f / 9),
    )
}

private fun LazyGridScope.parts(answer: Answer.Images, actions: SheetActions) {
    val post = answer.post
    val (sounds, tiles) = post.parts.partition { it.type == MediaType.Audio }
    wideItem("title") {
        MediaTitle(
            info = post.toMediaInfo(),
            label = null,
            modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 12.dp),
        )
    }
    wideItem("all") {
        RowGroup(Modifier.padding(bottom = 8.dp)) {
            row {
                AllRow(
                    title = stringResource(R.string.select_all),
                    chosen = answer.chosen.size,
                    count = post.parts.size,
                    onToggle = actions::toggleAll,
                    icon = R.drawable.ic_select_all,
                )
            }
        }
    }
    items(tiles, key = { "${it.type} ${it.position}" }, contentType = { "tile" }) { part ->
        PartTile(part, isChosen = part in answer.chosen, onToggle = { actions.toggle(part) })
    }
    if (sounds.isNotEmpty()) {
        wideItem("sounds") {
            RowGroup(Modifier.padding(top = 8.dp)) {
                rows(sounds, key = null) { part ->
                    CheckRow(
                        title = if (sounds.size == 1) stringResource(R.string.audio) else part.name,
                        checked = part in answer.chosen,
                        onCheckedChange = { actions.toggle(part) },
                        text = part.duration?.let { lengthText(it) },
                    )
                }
            }
        }
    }
    if (post.isCut) {
        wideItem("cut") {
            Text(
                text = stringResource(R.string.post_is_cut, post.parts.size),
                modifier = Modifier.padding(start = 8.dp, top = 12.dp, end = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** An image or a video. Those that nobody wants fade into the background. */
@Composable
private fun PartTile(part: PostPart, isChosen: Boolean, onToggle: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val name = part.name
    val picture =
        remember(part) {
            // Some websites show their images only to their own pages.
            val headers = NetworkHeaders.Builder().set("Referer", part.page.origin).build()
            part.previewUrl
                .ifEmpty { null }
                ?.let { ImageRequest.Builder(context).data(it).httpHeaders(headers).build() }
        }
    val strength by
        animateFloatAsState(
            targetValue = if (isChosen) 1f else 0.35f,
            animationSpec = curves.defaultEffectsSpec(),
        )
    val interactions = remember { MutableInteractionSource() }
    Box(
        Modifier.springy(interactions)
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(SelkieShapes.Media)
            .toggleable(
                value = isChosen,
                interactionSource = interactions,
                indication = ripple(),
                role = Role.Checkbox,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onToggle()
            }
            .semantics { contentDescription = name },
    ) {
        MediaPreview(
            picture = picture,
            type = part.type,
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = strength },
        ) {
            if (part.type == MediaType.Video) {
                LengthLabel(part.duration)
            }
        }
        val motion = curves
        AnimatedVisibility(
            visible = isChosen,
            modifier = Modifier.align(Alignment.TopEnd).inCornerOf(SelkieShapes.Media),
            enter = scaleIn(LocalMotion.current.jumping()) + fadeIn(motion.fastEffectsSpec()),
            exit = scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
        ) {
            // Not while somebody only scrolls through a post in which everything is chosen.
            ChosenMark(isNew = remember { transition.currentState == EnterExitState.PreEnter })
        }
    }
}

@Composable
private fun ChosenMark(isNew: Boolean) {
    val colors = MaterialTheme.colorScheme
    LivelyIcon(
        icon = R.drawable.ic_check,
        interactions = null,
        modifier = Modifier.background(colors.primary, SelkieShapes.Pill).padding(3.dp).size(18.dp),
        tint = colors.onPrimary,
        room = 3.dp,
        isNew = isNew,
    )
}

@Composable
private fun DownloadButton(
    answer: Answer.Images,
    isSaved: Boolean,
    showsMore: Boolean,
    onShowMore: (Boolean) -> Unit,
    actions: SheetActions,
) {
    val count = answer.chosen.size
    val hasOnlyImages = answer.chosen.all { it.type == MediaType.Image }
    MainSplitButton(
        text =
            if (isSaved) stringResource(R.string.download_again)
            else if (count == 0 || answer.post.parts.size == 1) stringResource(R.string.download)
            else if (hasOnlyImages) pluralStringResource(R.plurals.download_images, count, count)
            else pluralStringResource(R.plurals.download_files, count, count),
        onClick = actions::download,
        isOpen = showsMore,
        onOpenChange = onShowMore,
        moreLabel = stringResource(R.string.more_options),
        modifier = Modifier.fillMaxWidth(),
        icon = R.drawable.ic_download,
        enabled = count > 0,
    )
}

private val PostPart.name: String
    @Composable
    @ReadOnlyComposable
    get() {
        val text =
            when (type) {
                MediaType.Image -> R.string.image_number
                MediaType.Video -> R.string.video_number
                MediaType.Audio -> R.string.audio_number
            }
        return stringResource(text, position, siblings)
    }

/** For example `https://www.example.com/`, without anything that says more about the page. */
private val String.origin: String
    get() =
        substringBefore("://", "https") + "://" + substringAfter("://").substringBefore('/') + "/"

private val TileGap = 4.dp
