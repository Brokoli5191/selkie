package app.brokoli5191.selkie.ui.settings

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.settings.ColorStyle
import app.brokoli5191.selkie.settings.SeedColor
import app.brokoli5191.selkie.ui.component.DividingText
import app.brokoli5191.selkie.ui.component.PageDots
import app.brokoli5191.selkie.ui.component.PlainRow
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.animatedShape
import app.brokoli5191.selkie.ui.component.springy
import app.brokoli5191.selkie.ui.icon.LivelyIcon
import app.brokoli5191.selkie.ui.theme.CardGap
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.RowGap
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.becomeCookie
import app.brokoli5191.selkie.ui.theme.curves
import app.brokoli5191.selkie.ui.theme.fadingColor
import app.brokoli5191.selkie.ui.theme.inset
import app.brokoli5191.selkie.ui.theme.isDark
import app.brokoli5191.selkie.ui.theme.nextColors
import app.brokoli5191.selkie.ui.theme.selkieColors
import app.brokoli5191.selkie.ui.theme.turnedInto

/**
 * All colors of Selkie, a few of them at a time.
 *
 * @param selected null while the colors come from somewhere else
 */
@Composable
internal fun RowPlace.SeedColorRow(
    selected: SeedColor?,
    style: ColorStyle,
    onSelect: (SeedColor) -> Unit,
) {
    val isDark = nextColors.isDark
    PlainRow(padding = PaddingValues(vertical = CardGap)) {
        Column {
            ColorTitle(R.string.color, selected?.label)
            BoxWithConstraints {
                val seeds = SeedColor.entries
                val pages = seeds.chunked(if (maxWidth < 560.dp) 4 else seeds.size)
                val pager =
                    rememberPagerState(
                        initialPage = pages.indexOfFirst { selected in it }.coerceAtLeast(0),
                        pageCount = { pages.size },
                    )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    HorizontalPager(
                        state = pager,
                        // They slide out of the card and not only out of the space inside.
                        contentPadding = PaddingValues(horizontal = CardGap),
                        pageSpacing = CardGap,
                    ) { page ->
                        Tiles {
                            for (seed in pages[page]) {
                                ColorTile(
                                    colors =
                                        remember(seed, style, isDark) {
                                            selkieColors(isDark, seed, style)
                                        },
                                    name = stringResource(seed.label),
                                    isSelected = seed == selected,
                                    onSelect = { onSelect(seed) },
                                    height = 76.dp,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    if (pages.size > 1) {
                        PageDots(pager, Modifier.padding(top = 12.dp, bottom = 6.dp))
                    }
                }
            }
        }
    }
}

/** What becomes of the chosen color. */
@Composable
internal fun RowPlace.ColorStyleRow(
    selected: ColorStyle,
    seed: SeedColor,
    onSelect: (ColorStyle) -> Unit,
) {
    val isDark = nextColors.isDark
    PlainRow(padding = PaddingValues(vertical = CardGap)) {
        Column {
            ColorTitle(R.string.color_style, selected.label)
            Tiles(Modifier.padding(horizontal = CardGap)) {
                for (style in ColorStyle.entries) {
                    ColorTile(
                        colors =
                            remember(seed, style, isDark) { selkieColors(isDark, seed, style) },
                        name = stringResource(style.label),
                        isSelected = style == selected,
                        onSelect = { onSelect(style) },
                        height = 60.dp,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** What can be chosen here, and at the end of the line what is. */
@Composable
private fun ColorTitle(@StringRes title: Int, @StringRes chosen: Int?) {
    val motion = curves
    FlowRow(
        modifier =
            Modifier.fillMaxWidth().padding(start = 20.dp, top = 6.dp, end = 20.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        DividingText(stringResource(title))
        AnimatedContent(
            targetState = chosen,
            transitionSpec = {
                (slideInVertically(motion.defaultSpatialSpec()) { it / 2 } +
                        fadeIn(motion.defaultEffectsSpec()))
                    .togetherWith(
                        slideOutVertically(motion.defaultSpatialSpec()) { -it / 2 } +
                            fadeOut(motion.fastEffectsSpec()),
                    )
            },
            contentAlignment = Alignment.CenterEnd,
        ) {
            Text(
                text = if (it == null) "" else stringResource(it),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun Tiles(modifier: Modifier = Modifier, tiles: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(RowGap),
        content = tiles,
    )
}

/**
 * Shows what the app will look like, which is not the seed color itself.
 *
 * @param colors the whole theme that belongs to it
 */
@Composable
private fun ColorTile(
    colors: ColorScheme,
    name: String,
    isSelected: Boolean,
    onSelect: () -> Unit,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val interactions = remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    val background =
        fadingColor(
            isOn = isSelected,
            on = MaterialTheme.colorScheme.secondaryContainer,
            off = MaterialTheme.colorScheme.inset,
        )
    val shape =
        when {
            isPressed -> SelkieShapes.TilePressed
            isSelected -> SelkieShapes.Pill
            else -> SelkieShapes.InCard
        }
    Box(
        modifier =
            modifier
                .springy(interactions)
                .height(height)
                .clip(animatedShape(shape))
                .drawBehind { drawRect(background) }
                .selectable(
                    selected = isSelected,
                    interactionSource = interactions,
                    indication = ripple(),
                    role = Role.RadioButton,
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onSelect()
                }
                .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        ColorDisc(colors, isSelected, Modifier.size(height - 24.dp))
    }
}

/** The three colors of a theme. The disc of the chosen one becomes a cookie with a check mark. */
@Composable
private fun ColorDisc(colors: ColorScheme, isChosen: Boolean, modifier: Modifier = Modifier) {
    val motion = curves
    val sample by turnedInto(remember(colors) { DiscColors(colors) }, mix = DiscColors::mixedWith)
    val waves by animateFloatAsState(if (isChosen) 1f else 0f, motion.slowSpatialSpec())
    val outline = remember { Path() }
    Box(
        modifier.drawBehind {
            outline.becomeCookie(center, size.minDimension / 2, waves)
            clipPath(outline) {
                drawRect(sample.upper)
                drawRect(sample.start, topLeft = Offset(0f, center.y), size = size / 2f)
                drawRect(sample.end, topLeft = center, size = size / 2f)
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = isChosen,
            enter = scaleIn(LocalMotion.current.jumping()) + fadeIn(motion.fastEffectsSpec()),
            exit = scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(0.5f).background(sample.coin, SelkieShapes.Pill),
                contentAlignment = Alignment.Center,
            ) {
                LivelyIcon(
                    icon = R.drawable.ic_check,
                    interactions = null,
                    modifier = Modifier.fillMaxSize(0.75f),
                    tint = sample.mark,
                    // The color that was chosen before the page came up is no news.
                    isNew = remember { transition.currentState == EnterExitState.PreEnter },
                )
            }
        }
    }
}

private class DiscColors(
    val upper: Color,
    val start: Color,
    val end: Color,
    val coin: Color,
    val mark: Color,
) {
    constructor(
        theme: ColorScheme,
    ) : this(
        upper = theme.primary,
        start = theme.secondary,
        end = theme.tertiary,
        coin = theme.primaryContainer,
        mark = theme.onPrimaryContainer,
    )

    fun mixedWith(other: DiscColors, share: Float) =
        DiscColors(
            upper = lerp(upper, other.upper, share),
            start = lerp(start, other.start, share),
            end = lerp(end, other.end, share),
            coin = lerp(coin, other.coin, share),
            mark = lerp(mark, other.mark, share),
        )
}

@get:StringRes
private val SeedColor.label: Int
    get() =
        when (this) {
            SeedColor.Water -> R.string.color_water
            SeedColor.Amber -> R.string.color_amber
            SeedColor.Moss -> R.string.color_moss
            SeedColor.Brick -> R.string.color_brick
            SeedColor.Raspberry -> R.string.color_raspberry
            SeedColor.Lilac -> R.string.color_lilac
            SeedColor.Ink -> R.string.color_ink
            SeedColor.Spruce -> R.string.color_spruce
        }

@get:StringRes
private val ColorStyle.label: Int
    get() =
        when (this) {
            ColorStyle.Balanced -> R.string.color_style_balanced
            ColorStyle.Muted -> R.string.color_style_muted
            ColorStyle.Vivid -> R.string.color_style_vivid
            ColorStyle.Playful -> R.string.color_style_playful
            ColorStyle.Gray -> R.string.color_style_gray
        }
