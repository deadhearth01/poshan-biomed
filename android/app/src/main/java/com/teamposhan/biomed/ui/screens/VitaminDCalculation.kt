package com.teamposhan.biomed.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.domain.report.stored
import com.teamposhan.biomed.domain.risk.VitaminDRiskModel
import com.teamposhan.biomed.domain.skin.SkinMeasurement
import com.teamposhan.biomed.domain.skin.SkinType
import com.teamposhan.biomed.domain.skin.SunExposureFactor
import com.teamposhan.biomed.text.Words
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.Gap
import com.teamposhan.biomed.ui.components.MicroIcon
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.StatusChip
import com.teamposhan.biomed.ui.components.WhyContent
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import com.teamposhan.biomed.ui.theme.riskColors
import kotlin.math.roundToInt

/**
 * The working, shown with this child's own numbers.
 *
 * Every module explains its arithmetic on the About page; this one also shows the
 * intermediate values for the specific reading, because unlike a questionnaire score the
 * inputs here are invisible — nobody can check a colour measurement by remembering what
 * they answered.
 */
@Composable
internal fun SkinCalculationSection(ita: Double, measurement: SkinMeasurement?) {
    val guidance = SunExposureFactor.forIta(ita)

    // Folded away. It is for whoever asks where the number came from, and it is long.
    var open by rememberSaveable { mutableStateOf(false) }
    PoshanCard(onClick = { open = !open }, contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("How the skin reading was worked out"), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (open && Words.language != "en") Text(tr("This part is in English."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (!open) return
    Gap(8)

    if (measurement != null) {
        val m = measurement
        CalcCard(
            title = "1. Which pixels were used",
            formula = "kept ${m.rawPatch.keptPixels} of ${m.rawPatch.totalPixels}\n" +
                "dropped as shine     ${m.rawPatch.rejectedSpecular}\n" +
                "dropped as not skin  ${m.rawPatch.rejectedNonSkin}\n" +
                "middle colour = R ${m.rawPatch.r}  G ${m.rawPatch.g}  B ${m.rawPatch.b}",
            explanation = "Shiny spots are the light bouncing off the skin, not the skin " +
                "itself, so they are thrown away. What is left is checked to make sure it " +
                "really is skin and not hair, cloth or background. Then the middle value is " +
                "taken, so one stray hair or speck of dirt cannot change the answer.",
            source = "Shafer dichromatic reflection model 1985; Chai & Ngan skin-colour " +
                "thresholds 1999.",
        )
        CalcCard(
            title = "2. Removing the colour and the strength of the light",
            formula = if (m.usedCard) {
                "grey card looked like  R ${m.cardPatch?.r}  G ${m.cardPatch?.g}  " +
                    "B ${m.cardPatch?.b}\n" +
                    "the card is really a middle grey (118), so shift it back to that\n" +
                    "apply the same shift to the skin\n" +
                    "skin becomes  R ${m.balancedR}  G ${m.balancedG}  B ${m.balancedB}"
            } else {
                "no grey card in the picture - nothing corrected"
            },
            explanation = "A yellow bulb makes everything look yellow. The grey card is " +
                "known to have no colour of its own, so whatever colour it picks up came " +
                "from the light in the room. Taking that colour off the card takes it off " +
                "the skin too, and the same goes for how strong the light is. This is what makes a reading indoors mean the same as a " +
                "reading outside.",
            source = "Von Kries colour adaptation.",
        )
        CalcCard(
            title = "3. Turning colour into numbers",
            formula = "camera colour -> true brightness -> standard colour scale\n" +
                "lightness  L* = ${"%.1f".format(m.lab.l)}\n" +
                "red-green  a* = ${"%.1f".format(m.lab.a)}   (thrown away)\n" +
                "yellow-blue b* = ${"%.1f".format(m.lab.b)}",
            explanation = "Two numbers describe the skin: how light it is, and how yellow " +
                "it is. The red number is worked out too but deliberately dropped, because " +
                "it mostly shows blood under the skin, which changes when a child cries or " +
                "is warm and has nothing to do with skin tone.",
        )
    }

    CalcCard(
        title = if (measurement != null) "4. The skin tone angle" else "The skin tone angle",
        formula = "angle = arctan((lightness − 50) ÷ yellowness)\n" +
            "      = ${"%.1f".format(ita)}°  → ${guidance.category}",
        explanation = "Lightness and yellowness are combined into one number. A higher " +
            "number means lighter skin, a lower number means darker skin. This is the " +
            "standard way skin tone is measured in research.",
        source = "Chardon, Cretois & Hourseau 1991; categories: very light above 55°, " +
            "light 41-55°, intermediate 28-41°, tan 10-28°, brown -30 to " +
            "10°, dark below -30°.",
    )
    CalcCard(
        title = "What this does NOT tell you",
        formula = "skin tone vs blood vitamin D level:  almost no link",
        explanation = "Skin tone cannot tell us whether a child's vitamin D is low or high. " +
            "Two children with exactly the same skin can have very different levels, and " +
            "the difference between them is about four times larger than anything skin tone " +
            "can predict. This measurement says what the skin tone is, and nothing more.",
    )
}

internal val whySkinTone = WhyContent(
    title = "How can a camera tell this?",
    plain = "It cannot see vitamin D. What it sees is how light or dark the skin is, and it says so as one number.",
    technical = "A grey card in the picture tells the app what colour the light is, so that " +
        "colour can be taken off the skin. Shiny spots and anything that is not skin are " +
        "dropped first. The remaining colour is converted to a standard scale and combined " +
        "into one angle (ITA). Auto brightness and auto colour on the camera are switched " +
        "off, otherwise the phone keeps re-correcting the picture underneath the " +
        "measurement. Nothing is sharpened or brightened - that would change the very " +
        "number being measured.",
    evidence = "Chardon et al. 1991 (the skin tone angle); Del Bino & Bernerd 2013 (angle " +
        "against measured pigment); Von Kries colour adaptation; Chai & Ngan 1999 (skin " +
        "detection).",
    limitation = "This is not a vitamin D test. Compared against real blood tests, skin " +
        "tone explains only about one twentieth of the difference between children. It " +
        "cannot say whether a child's vitamin D is low or high.",
)


/** The skin as it was measured: its type and the angle behind it, and nothing to do about it. */
@Composable
internal fun SkinTypeCard(ita: Double, type: SkinType) {
    PoshanCard(contentPadding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Skin type {0}", type.roman), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("${tr(type.itaLabel)} · ${tr(type.plain)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusChip("${ita.roundToInt()}°", MaterialTheme.colorScheme.primary)
        }
        if (SkinType.marginToEdge(ita) < SkinType.BORDERLINE_MARGIN) {
            Gap(10)
            // The reading's own error budget is 3-7 degrees of ITA, so a result this close to
            // a boundary could sit either side of it. Saying so is cheaper than pretending.
            Text(
                tr("This reading is close to the line between two skin types, so it could go either way. Take it again in better light if it matters."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
