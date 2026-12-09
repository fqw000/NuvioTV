package com.nuvio.tv.ui.screens.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.ui.theme.NuvioTheme

private val LETTER_ROWS = listOf(
    "QWERTYUIOP",
    "ASDFGHJKL",
    "ZXCVBNM"
)

private val NUMBER_ROWS = listOf(
    "123",
    "456",
    "7890"
)

private val NUMBER_PAD_WIDTH = 200.dp

/**
 * TVBox-style always-visible on-screen keyboard: an action row (搜索 / 清空 / 删除)
 * followed by A-Z and 0-9 key rows. Every key is D-pad focusable and appends its
 * character to the query via [onKey].
 */
@Composable
fun SearchKeyboard(
    onKey: (String) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    entryFocusRequester: FocusRequester? = null
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)
        ) {
            KeyboardActionButton(
                label = stringResource(R.string.search_keyboard_search),
                onClick = onSearch,
                modifier = Modifier
                    .weight(1f)
                    .then(
                        entryFocusRequester?.let { Modifier.focusRequester(it) } ?: Modifier
                    )
            )
            KeyboardActionButton(
                label = stringResource(R.string.search_keyboard_clear),
                onClick = onClear,
                modifier = Modifier.weight(1f)
            )
            KeyboardActionButton(
                label = stringResource(R.string.search_keyboard_delete),
                onClick = onDelete,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs)
            ) {
                LETTER_ROWS.forEach { rowLetters ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs)
                    ) {
                        rowLetters.forEach { character ->
                            KeyboardKey(
                                label = character.toString(),
                                onClick = { onKey(character.toString()) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
            Column(
                modifier = Modifier.width(NUMBER_PAD_WIDTH),
                verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs)
            ) {
                NUMBER_ROWS.forEach { rowDigits ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs)
                    ) {
                        rowDigits.forEach { digit ->
                            KeyboardKey(
                                label = digit.toString(),
                                onClick = { onKey(digit.toString()) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyboardKey(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .border(
                width = if (focused) NuvioTheme.spacing.xxs else NuvioTheme.spacing.hairline,
                color = if (focused) NuvioTheme.colors.FocusRing else NuvioTheme.colors.Border,
                shape = RoundedCornerShape(NuvioTheme.radii.md)
            )
            .background(
                color = NuvioTheme.colors.BackgroundCard,
                shape = RoundedCornerShape(NuvioTheme.radii.md)
            )
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleLarge,
            color = NuvioTheme.colors.TextPrimary
        )
    }
}

@Composable
private fun KeyboardActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.colors(
            containerColor = NuvioTheme.colors.BackgroundCard,
            contentColor = NuvioTheme.colors.TextPrimary,
            focusedContainerColor = NuvioTheme.colors.FocusBackground,
            focusedContentColor = NuvioTheme.colors.Primary
        ),
        shape = ButtonDefaults.shape(RoundedCornerShape(NuvioTheme.radii.md))
    ) {
        Text(text = label)
    }
}
