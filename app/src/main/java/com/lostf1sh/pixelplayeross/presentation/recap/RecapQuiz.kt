@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.lostf1sh.pixelplayeross.presentation.recap

import android.content.res.Resources
import androidx.compose.ui.platform.LocalResources
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lostf1sh.pixelplayeross.R
import java.text.NumberFormat

// region Quiz

/**
 * "Guess first" page: a question and three or four options. Picking one locks the quiz, pops the
 * right answer and says how the guess went; the ranking itself follows on the next slide.
 */
@Composable
internal fun RecapQuizSlide(
    slide: RecapSlide.Quiz,
    palette: RecapPalette,
    reveal: () -> Float,
    isActive: Boolean,
    contentPadding: PaddingValues,
    scrollState: ScrollState,
    answer: Int?,
    onAnswer: (Int) -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    val numbers = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val optionLabels = slide.options.map { option ->
        option.minutes?.let { stringResource(R.string.recap_quiz_minutes_option, numbers.format(it)) } ?: option.title
    }
    val question = stringResource(
        when (slide.kind) {
            RecapQuizKind.ARTIST -> R.string.recap_quiz_artist_question
            RecapQuizKind.SONG -> R.string.recap_quiz_song_question
            RecapQuizKind.MINUTES -> R.string.recap_quiz_minutes_question
        },
        slide.year
    )

    Box(Modifier.fillMaxSize()) {
        RecapBackdropShape(
            shape = MaterialShapes.Clover8Leaf.toShape(),
            color = palette.accent.copy(alpha = 0.22f),
            active = isActive,
            size = 300.dp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 110.dp, y = 40.dp)
        )
        RecapSlideColumn(contentPadding = contentPadding, scrollState = scrollState) {
            RecapSticker(
                text = stringResource(R.string.recap_quiz_kicker),
                palette = palette,
                modifier = Modifier.recapReveal(reveal, order = 0)
            )
            Spacer(Modifier.height(16.dp))
            RecapHeadline(
                text = question,
                color = palette.content,
                maxFontSize = 40.sp,
                maxLines = 3,
                weight = 900,
                modifier = Modifier.recapReveal(reveal, order = 1)
            )
            Spacer(Modifier.height(24.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                slide.options.forEachIndexed { index, option ->
                    QuizOptionRow(
                        option = option,
                        label = optionLabels[index],
                        kind = slide.kind,
                        palette = palette,
                        state = when {
                            answer == null -> QuizOptionState.OPEN
                            index == slide.answerIndex -> QuizOptionState.RIGHT
                            index == answer -> QuizOptionState.WRONG_PICK
                            else -> QuizOptionState.OTHER
                        },
                        onClick = { if (answer == null) onAnswer(index) },
                        modifier = Modifier.recapReveal(reveal, order = 2 + index)
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            if (answer == null) {
                RecapBody(
                    text = stringResource(R.string.recap_quiz_hint),
                    color = palette.content,
                    modifier = Modifier.recapReveal(reveal, order = 3 + slide.options.size)
                )
            }
            AnimatedVisibility(
                visible = answer != null,
                enter = fadeIn() + scaleIn(
                    initialScale = 0.6f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                )
            ) {
                val right = answer == slide.answerIndex
                Column {
                    RecapHeadline(
                        text = stringResource(if (right) R.string.recap_quiz_right else R.string.recap_quiz_wrong),
                        color = palette.content,
                        maxFontSize = 48.sp,
                        maxLines = 1,
                        weight = 950
                    )
                    Spacer(Modifier.height(4.dp))
                    RecapBody(
                        text = if (right) {
                            stringResource(R.string.recap_quiz_right_detail)
                        } else {
                            stringResource(R.string.recap_quiz_answer, optionLabels[slide.answerIndex])
                        },
                        color = palette.content
                    )
                }
            }
        }
    }
}

private enum class QuizOptionState { OPEN, RIGHT, WRONG_PICK, OTHER }

@Composable
private fun QuizOptionRow(
    option: RecapQuizOption,
    label: String,
    kind: RecapQuizKind,
    palette: RecapPalette,
    state: QuizOptionState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val container by animateColorAsState(
        when (state) {
            QuizOptionState.RIGHT -> palette.accent
            QuizOptionState.WRONG_PICK -> palette.content.copy(alpha = 0.28f)
            else -> palette.content.copy(alpha = 0.1f)
        },
        label = "quizOptionContainer"
    )
    val ink = if (state == QuizOptionState.RIGHT) palette.onAccent else palette.content
    val scale by animateFloatAsState(
        if (state == QuizOptionState.RIGHT) 1.05f else 1f,
        spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "quizOptionScale"
    )
    val fade by animateFloatAsState(if (state == QuizOptionState.OTHER) 0.45f else 1f, label = "quizOptionFade")

    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = fade
            }
            .clip(RoundedCornerShape(24.dp))
            .background(container)
            .clickable(enabled = state == QuizOptionState.OPEN, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (kind != RecapQuizKind.MINUTES) {
            RecapArtwork(
                model = option.artUri,
                shape = if (kind == RecapQuizKind.ARTIST) CircleShape else RoundedCornerShape(12.dp),
                palette = palette,
                monogram = if (kind == RecapQuizKind.ARTIST) rememberMonogram(option.title) else null,
                targetSizePx = 160,
                modifier = Modifier.size(48.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = rememberRecapFlexFont(weight = 760, width = 108f),
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!option.subtitle.isNullOrBlank()) {
                Text(
                    text = option.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = ink.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        when (state) {
            QuizOptionState.RIGHT -> Icon(
                Icons.Rounded.Check,
                contentDescription = stringResource(R.string.recap_cd_quiz_correct),
                tint = ink
            )
            QuizOptionState.WRONG_PICK -> Icon(
                Icons.Rounded.Close,
                contentDescription = stringResource(R.string.recap_cd_quiz_your_pick),
                tint = ink
            )
            else -> Unit
        }
    }
}

// endregion

// region Taste identity

@Composable
internal fun RecapTasteSlide(
    slide: RecapSlide.Taste,
    palette: RecapPalette,
    reveal: () -> Float,
    isActive: Boolean,
    contentPadding: PaddingValues,
    scrollState: ScrollState
) {
    val taste = slide.taste
    val locale = LocalConfiguration.current.locales[0]
    val percent = remember(locale) { NumberFormat.getPercentInstance(locale) }

    Box(Modifier.fillMaxSize()) {
        RecapBackdropShape(
            shape = MaterialShapes.Flower.toShape(),
            color = palette.accent.copy(alpha = 0.2f),
            active = isActive,
            size = 320.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 120.dp, y = 110.dp)
        )
        RecapSlideColumn(contentPadding = contentPadding, scrollState = scrollState) {
            RecapSticker(
                text = stringResource(R.string.recap_taste_kicker),
                palette = palette,
                modifier = Modifier.recapReveal(reveal, order = 0)
            )
            Spacer(Modifier.height(16.dp))
            RecapHeadline(
                text = recapTasteTitle(taste),
                color = palette.content,
                maxFontSize = 52.sp,
                maxLines = 3,
                weight = 950,
                modifier = Modifier.recapReveal(reveal, order = 1)
            )
            Spacer(Modifier.height(12.dp))
            RecapBody(
                text = recapTasteDescription(taste, percent.format(taste.leaderShare.toDouble())),
                color = palette.content,
                modifier = Modifier.recapReveal(reveal, order = 2)
            )
            Spacer(Modifier.height(28.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .recapReveal(reveal, order = 3)
                    .clip(RoundedCornerShape(28.dp))
                    .background(palette.content.copy(alpha = 0.1f))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = stringResource(R.string.recap_taste_variety),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = rememberRecapFlexFont(weight = 700, width = 108f),
                        color = palette.content
                    )
                    RecapCountUpText(
                        target = taste.varietyScore.toLong(),
                        progress = { revealSpan(reveal(), start = 0.25f, length = 0.7f) },
                        color = palette.content,
                        maxFontSize = 56.sp,
                        minFontSize = 32.sp
                    )
                    Text(
                        text = "/100",
                        modifier = Modifier.padding(start = 2.dp, bottom = 6.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = rememberRecapFlexFont(weight = 700, width = 108f),
                        color = palette.content.copy(alpha = 0.7f)
                    )
                }
                VarietyMeter(score = taste.varietyScore, palette = palette, reveal = reveal)
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .recapReveal(reveal, order = 4),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RecapStatTile(
                    label = stringResource(
                        if (taste.byGenre) R.string.recap_summary_top_genre else R.string.recap_summary_top_artist
                    ),
                    value = taste.leader,
                    detail = percent.format(taste.leaderShare.toDouble()),
                    color = palette.content,
                    modifier = Modifier.weight(1f)
                )
                RecapStatTile(
                    label = stringResource(R.string.recap_taste_artists),
                    value = NumberFormat.getIntegerInstance(locale).format(taste.artistCount),
                    color = palette.content,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/** Ten chunky pills that fill up to the variety score as the slide reveals. */
@Composable
private fun VarietyMeter(score: Int, palette: RecapPalette, reveal: () -> Float) {
    val filled = (score + 5) / 10
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(10) { index ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(18.dp)
                    .clip(CircleShape)
                    .background(palette.content.copy(alpha = 0.14f))
            ) {
                if (index < filled) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val grow = revealFraction(reveal(), order = 4f + index * 0.35f)
                                alpha = grow
                                scaleY = grow
                            }
                            .clip(CircleShape)
                            .background(palette.accent)
                    )
                }
            }
        }
    }
}

@Composable
internal fun recapTasteTitle(taste: RecapTaste): String = recapTasteTitle(LocalResources.current, taste)

internal fun recapTasteTitle(resources: Resources, taste: RecapTaste): String = when (taste.identity) {
    RecapTasteIdentity.DEVOTEE -> resources.getString(
        if (taste.byGenre) R.string.recap_taste_devotee_genre else R.string.recap_taste_devotee_artist,
        taste.leader
    )
    RecapTasteIdentity.EXPLORER -> resources.getString(
        if (taste.byGenre) R.string.recap_taste_explorer_genre else R.string.recap_taste_explorer_artist
    )
    RecapTasteIdentity.SHAPESHIFTER -> resources.getString(R.string.recap_taste_shapeshifter)
    RecapTasteIdentity.COMFORT -> resources.getString(R.string.recap_taste_comfort)
}

@Composable
private fun recapTasteDescription(taste: RecapTaste, leaderPercent: String): String =
    recapTasteDescription(LocalResources.current, taste, leaderPercent)

internal fun recapTasteDescription(resources: Resources, taste: RecapTaste, leaderPercent: String): String =
    when (taste.identity) {
        RecapTasteIdentity.DEVOTEE -> resources.getString(
            if (taste.byGenre) R.string.recap_taste_devotee_genre_desc else R.string.recap_taste_devotee_artist_desc,
            taste.leader,
            leaderPercent
        )
        RecapTasteIdentity.EXPLORER -> resources.getString(R.string.recap_taste_explorer_desc)
        RecapTasteIdentity.SHAPESHIFTER -> resources.getString(R.string.recap_taste_shapeshifter_desc)
        RecapTasteIdentity.COMFORT -> resources.getString(R.string.recap_taste_comfort_desc, taste.leader)
    }

// endregion

/** A tilted, sticker-like label that kicks off the louder slides. */
@Composable
internal fun RecapSticker(text: String, palette: RecapPalette, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(LocalConfiguration.current.locales[0]),
        modifier = modifier
            .rotate(-3f)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.accent)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        style = MaterialTheme.typography.labelLarge,
        fontFamily = rememberRecapFlexFont(weight = 860, width = 118f),
        letterSpacing = 1.2.sp,
        color = palette.onAccent,
        textAlign = TextAlign.Center,
        maxLines = 1
    )
}
