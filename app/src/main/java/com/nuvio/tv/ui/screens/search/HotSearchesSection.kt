package com.nuvio.tv.ui.screens.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.ui.components.FocusMarqueeText
import com.nuvio.tv.ui.theme.NuvioTheme

private const val HOT_SEARCH_ROWS = 3
private val HOT_SEARCH_GRID_HEIGHT = 132.dp
private val HOT_SEARCH_ITEM_WIDTH = 190.dp

/**
 * TVBox-style hint grid: hot searches or smart-box suggestions in three rows that scroll
 * horizontally. Long titles marquee while focused. The caller passes the already-filtered list.
 */
@Composable
fun HotSearchesSection(
    hotSearches: List<String>,
    title: String,
    onSearchSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (hotSearches.isEmpty()) return
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = NuvioTheme.colors.TextPrimary
        )

        LazyHorizontalGrid(
            rows = GridCells.Fixed(HOT_SEARCH_ROWS),
            modifier = Modifier
                .fillMaxWidth()
                .height(HOT_SEARCH_GRID_HEIGHT),
            horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xxs)
        ) {
            items(hotSearches, key = { it }) { hotTitle ->
                HotSearchButton(title = hotTitle, onClick = { onSearchSelected(hotTitle) })
            }
        }
    }
}

@Composable
private fun HotSearchButton(title: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Button(
        onClick = onClick,
        modifier = Modifier
            .width(HOT_SEARCH_ITEM_WIDTH)
            .fillMaxHeight()
            .onFocusChanged { focused = it.isFocused },
        colors = ButtonDefaults.colors(
            containerColor = NuvioTheme.colors.BackgroundCard,
            contentColor = NuvioTheme.colors.TextPrimary,
            focusedContainerColor = NuvioTheme.colors.FocusBackground,
            focusedContentColor = NuvioTheme.colors.Primary
        ),
        contentPadding = PaddingValues(
            horizontal = NuvioTheme.spacing.md,
            vertical = NuvioTheme.spacing.xs
        ),
        shape = ButtonDefaults.shape(RoundedCornerShape(NuvioTheme.radii.md))
    ) {
        FocusMarqueeText(
            text = title,
            focused = focused,
            style = MaterialTheme.typography.titleMedium
        )
    }
}
