package io.github.saravanaa2411.chessteacher.feature.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * The small variations under the main line: the top engine line of the shown game position
 * and the what-if moves the user tried. A tap on a row opens or closes that variation;
 * [onCloseVariation] closes the open one.
 *
 * The rows wrap their moves to as many lines as the text size needs. There is no fixed height
 * and no cut-off text, so the list stays readable with large text.
 */
@Composable
internal fun VariationsPanel(
    state: ReviewUiState,
    onVariationClick: (ReviewVariation) -> Unit,
    onCloseVariation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val variations = state.variations
    if (variations.isEmpty()) return
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = stringResource(R.string.review_variations_title),
            style = MaterialTheme.typography.titleSmall,
        )
        variations.forEach { variation ->
            VariationRow(variation = variation, onClick = { onVariationClick(variation) })
        }
        if (variations.any { it.open }) {
            TextButton(onClick = onCloseVariation) {
                Text(stringResource(R.string.review_variation_close))
            }
        }
    }
}

/** One variation: its name in small text and its moves below, wrapped as needed. */
@Composable
private fun VariationRow(variation: ReviewVariation, onClick: () -> Unit) {
    val name = stringResource(
        if (variation.engine) R.string.review_variation_engine else R.string.review_variation_whatif,
    )
    val moves = variationText(variation.startIndex, variation.sans, variation.truncated)
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = name,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = moves,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (variation.open) FontWeight.Bold else FontWeight.Normal,
                color = if (variation.open) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
