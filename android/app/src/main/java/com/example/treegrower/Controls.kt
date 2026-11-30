package com.example.treegrower

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.example.treegrowthsimulation.tree.TreeSpecies
import kotlin.math.cos
import kotlin.math.sin

/** "OAK" becomes "Oak". */
internal fun displayName(species: TreeSpecies): String =
    species.name.lowercase().replaceFirstChar { it.uppercase() }

/**
 * A tiny picture of a species: three of its leaves, in its leaf shape and colour,
 * fanned out above a stem in its bark colour. The shapes come from LeafShape.
 */
@Composable
fun SpeciesGlyph(species: TreeSpecies, modifier: Modifier = Modifier) {

    val path = remember { Path() }

    Canvas(modifier = modifier) {

        val outline = species.leafShape.outline(10)
        val stemBase = Offset(size.width / 2f, size.height * 0.96f)
        val stemTop = Offset(size.width / 2f, size.height * 0.64f)

        drawLine(
            color = hsvColor(species.barkHue, species.barkSaturation, species.barkBrightness * 1.25),
            start = stemBase,
            end = stemTop,
            strokeWidth = size.width * 0.09f,
            cap = StrokeCap.Round
        )

        val length = size.height * 0.56
        val fill = hsvColor(species.leafHue, 0.65, 0.55)

        // -90 degrees points straight up
        for (angle in doubleArrayOf(-62.0, -90.0, -118.0)) {

            val radians = Math.toRadians(angle)
            val c = cos(radians)
            val s = sin(radians)

            path.reset()

            for (i in 0 until outline.size / 2) {
                val x = outline[2 * i] * length
                val y = outline[2 * i + 1] * length
                val px = (stemTop.x + x * c - y * s).toFloat()
                val py = (stemTop.y + x * s + y * c).toFloat()

                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }

            path.close()
            drawPath(path, fill)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeciesCard(
    species: TreeSpecies,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) colors.primaryContainer else colors.surfaceVariant,
        border = if (selected) BorderStroke(2.dp, colors.primary) else null
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            SpeciesGlyph(species, Modifier.size(46.dp))
            Spacer(Modifier.height(4.dp))
            Text(
                text = displayName(species),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

/** A small see-through button that sits on the sky. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.22f),
        contentColor = Color.White
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

/** The bottom panel: species, seed and the grow button. */
@Composable
fun ControlPanel(
    species: TreeSpecies,
    onSpecies: (TreeSpecies) -> Unit,
    seedText: String,
    onSeedText: (String) -> Unit,
    onApplySeed: () -> Unit,
    onCopySeed: () -> Unit,
    onGrow: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 16.dp
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TreeSpecies.values().forEach { option ->
                    SpeciesCard(
                        species = option,
                        selected = option == species,
                        onClick = { onSpecies(option) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = seedText,
                    onValueChange = onSeedText,
                    modifier = Modifier.weight(1f),
                    label = { Text("Seed") },
                    singleLine = true,
                    isError = seedText.toLongOrNull() == null,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { onApplySeed() })
                )

                FilledTonalButton(onClick = onCopySeed) {
                    Text("Copy")
                }
            }

            Button(
                onClick = onGrow,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Grow a new tree", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
