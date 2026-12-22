@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.lostf1sh.pixelplayeross.presentation.recap

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.RoundedPolygon
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.stats.ListeningPersonality
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// region Persona slide

/** "Your listener type": the emblem, its name and number, what it says, and two trait chips. */
@Composable
internal fun RecapPersonaSlide(
    slide: RecapSlide.Persona,
    palette: RecapPalette,
    reveal: () -> Float,
    isActive: Boolean,
    contentPadding: PaddingValues,
    scrollState: ScrollState
) {
    val persona = slide.persona
    RecapSlideColumn(
        contentPadding = contentPadding,
        scrollState = scrollState,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        RecapSticker(
            text = stringResource(R.string.recap_persona_kicker),
            palette = palette,
            modifier = Modifier.recapReveal(reveal, order = 0)
        )
        Spacer(Modifier.height(20.dp))
        RecapPersonaEmblem(
            persona = persona,
            shapeColor = palette.accent,
            coreColor = palette.background,
            orbitColor = palette.content,
            active = isActive,
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .widthIn(max = 320.dp)
                .recapReveal(reveal, order = 1)
        )
        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.recap_persona_number, persona.number, RecapPersona.TYPE_COUNT),
            style = MaterialTheme.typography.labelLarge,
            fontFamily = rememberRecapFlexFont(weight = 720, width = 112f),
            letterSpacing = 1.sp,
            color = palette.content.copy(alpha = 0.72f),
            modifier = Modifier.recapReveal(reveal, order = 2)
        )
        Spacer(Modifier.height(6.dp))
        RecapHeadline(
            text = recapPersonaName(persona),
            color = palette.content,
            maxFontSize = 46.sp,
            maxLines = 2,
            weight = 950,
            modifier = Modifier.recapReveal(reveal, order = 2)
        )
        Spacer(Modifier.height(12.dp))
        RecapBody(
            text = stringResource(persona.time.personaLineRes) + " " + stringResource(persona.identity.personaLineRes),
            color = palette.content,
            modifier = Modifier.recapReveal(reveal, order = 3)
        )
        Spacer(Modifier.height(18.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.recapReveal(reveal, order = 4)
        ) {
            RecapChip(text = stringResource(persona.rhythm.labelRes), color = palette.content)
            RecapChip(text = stringResource(persona.source.labelRes), color = palette.content)
        }
    }
}

// endregion

// region Emblem

/**
 * The persona's emblem, drawn from Material expressive shapes only:
 * - taste picks the main shape (a chameleon's keeps changing),
 * - time of day picks the core shape cut into it,
 * - rhythm sets how many shapes orbit it, and source which shape they are.
 *
 * Everything turns slowly while [active]; the animation is read in layout and draw phases only.
 */
@Composable
internal fun RecapPersonaEmblem(
    persona: RecapPersona,
    shapeColor: Color,
    coreColor: Color,
    orbitColor: Color,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val spin = rememberSpin(active = active, periodMillis = 48_000)
    val orbitShape = persona.source.orbitPolygon.toShape()
    val coreShape = persona.time.corePolygon.toShape()
    val orbitCount = when (persona.rhythm) {
        RecapRhythm.EASYGOING -> 3
        RecapRhythm.STEADY -> 5
        RecapRhythm.RELENTLESS -> 8
    }

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(1f)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center
    ) {
        val diameter = maxWidth
        val mainModifier = Modifier.fillMaxSize(0.74f)
        if (persona.identity == RecapTasteIdentity.SHAPESHIFTER) {
            RecapMorphBlob(
                color = shapeColor,
                active = active,
                shapes = ShapeshifterPolygons,
                periodMillis = 18_000,
                modifier = mainModifier
            )
        } else {
            val mainShape = persona.identity.mainPolygon.toShape()
            Box(
                modifier = mainModifier
                    .graphicsLayer { rotationZ = if (persona.identity == RecapTasteIdentity.DEVOTEE) 0f else spin.value * 0.25f }
                    .clip(mainShape)
                    .background(shapeColor)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize(0.3f)
                .graphicsLayer { rotationZ = -spin.value * 0.5f }
                .clip(coreShape)
                .background(coreColor)
        )
        val orbitSize = diameter * 0.1f
        repeat(orbitCount) { index ->
            Box(
                modifier = Modifier
                    .offset {
                        val radius = (diameter * 0.44f).toPx()
                        val angle = Math.toRadians((spin.value + index * 360f / orbitCount).toDouble())
                        IntOffset((cos(angle) * radius).roundToInt(), (sin(angle) * radius).roundToInt())
                    }
                    .size(orbitSize)
                    .graphicsLayer { rotationZ = spin.value * 2f }
                    .clip(orbitShape)
                    .background(orbitColor.copy(alpha = 0.9f))
            )
        }
    }
}

private val ShapeshifterPolygons = listOf(
    MaterialShapes.Cookie9Sided,
    MaterialShapes.Clover4Leaf,
    MaterialShapes.Puffy,
    MaterialShapes.Cookie6Sided
)

private val RecapTasteIdentity.mainPolygon: RoundedPolygon
    get() = when (this) {
        RecapTasteIdentity.DEVOTEE -> MaterialShapes.Heart
        RecapTasteIdentity.EXPLORER -> MaterialShapes.Flower
        RecapTasteIdentity.SHAPESHIFTER -> MaterialShapes.Cookie9Sided
        RecapTasteIdentity.COMFORT -> MaterialShapes.Puffy
    }

private val ListeningPersonality.corePolygon: RoundedPolygon
    get() = when (this) {
        ListeningPersonality.EARLY_BIRD -> MaterialShapes.Sunny
        ListeningPersonality.DAYTIME -> MaterialShapes.Circle
        ListeningPersonality.EVENING -> MaterialShapes.Arch
        ListeningPersonality.NIGHT_OWL -> MaterialShapes.Gem
    }

private val RecapSource.orbitPolygon: RoundedPolygon
    get() = when (this) {
        RecapSource.COLLECTOR -> MaterialShapes.Square
        RecapSource.HYBRID -> MaterialShapes.PuffyDiamond
        RecapSource.STREAMER -> MaterialShapes.Circle
    }

// endregion

// region Names and colours

@Composable
internal fun recapPersonaName(persona: RecapPersona): String = stringResource(
    R.string.recap_persona_name,
    stringResource(
        when (persona.time) {
            ListeningPersonality.EARLY_BIRD -> R.string.recap_persona_time_early
            ListeningPersonality.DAYTIME -> R.string.recap_persona_time_day
            ListeningPersonality.EVENING -> R.string.recap_persona_time_evening
            ListeningPersonality.NIGHT_OWL -> R.string.recap_persona_time_night
        }
    ),
    stringResource(
        when (persona.identity) {
            RecapTasteIdentity.DEVOTEE -> R.string.recap_persona_identity_devotee
            RecapTasteIdentity.EXPLORER -> R.string.recap_persona_identity_explorer
            RecapTasteIdentity.SHAPESHIFTER -> R.string.recap_persona_identity_shapeshifter
            RecapTasteIdentity.COMFORT -> R.string.recap_persona_identity_comfort
        }
    )
)

private val ListeningPersonality.personaLineRes: Int
    get() = when (this) {
        ListeningPersonality.EARLY_BIRD -> R.string.recap_persona_line_early
        ListeningPersonality.DAYTIME -> R.string.recap_persona_line_day
        ListeningPersonality.EVENING -> R.string.recap_persona_line_evening
        ListeningPersonality.NIGHT_OWL -> R.string.recap_persona_line_night
    }

private val RecapTasteIdentity.personaLineRes: Int
    get() = when (this) {
        RecapTasteIdentity.DEVOTEE -> R.string.recap_persona_line_devotee
        RecapTasteIdentity.EXPLORER -> R.string.recap_persona_line_explorer
        RecapTasteIdentity.SHAPESHIFTER -> R.string.recap_persona_line_shapeshifter
        RecapTasteIdentity.COMFORT -> R.string.recap_persona_line_comfort
    }

private val RecapRhythm.labelRes: Int
    get() = when (this) {
        RecapRhythm.EASYGOING -> R.string.recap_persona_rhythm_easygoing
        RecapRhythm.STEADY -> R.string.recap_persona_rhythm_steady
        RecapRhythm.RELENTLESS -> R.string.recap_persona_rhythm_relentless
    }

private val RecapSource.labelRes: Int
    get() = when (this) {
        RecapSource.COLLECTOR -> R.string.recap_persona_source_collector
        RecapSource.HYBRID -> R.string.recap_persona_source_hybrid
        RecapSource.STREAMER -> R.string.recap_persona_source_streamer
    }

/**
 * The persona page's colours follow its time of day: a pale sunrise, a clear sky, a dusky
 * plum with coral, and a night with lilac. Each is one page colour, one ink and one pop.
 */
internal fun ListeningPersonality.personaPalette(): RecapPalette = when (this) {
    ListeningPersonality.EARLY_BIRD -> RecapPalette(
        background = Color(0xFFFFF0D6), content = Color(0xFF2A1A08),
        accent = Color(0xFFFF8A3D), onAccent = Color(0xFF2A1A08)
    )
    ListeningPersonality.DAYTIME -> RecapPalette(
        background = Color(0xFFD8ECFF), content = Color(0xFF0B1B33),
        accent = Color(0xFF2F6BFF), onAccent = Color(0xFFFFFFFF)
    )
    ListeningPersonality.EVENING -> RecapPalette(
        background = Color(0xFF2B1433), content = Color(0xFFFFEDE6),
        accent = Color(0xFFFF7E6B), onAccent = Color(0xFF2B1433)
    )
    ListeningPersonality.NIGHT_OWL -> RecapPalette(
        background = Color(0xFF100C24), content = Color(0xFFF1ECFF),
        accent = Color(0xFFA48BFF), onAccent = Color(0xFF100C24)
    )
}

// endregion
