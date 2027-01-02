package io.github.saravanaa2411.kuttyknight.feature.play

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppBoardStyle
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppMode
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppTextSize
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppTheme
import io.github.saravanaa2411.kuttyknight.core.data.settings.SoundVolume
import io.github.saravanaa2411.kuttyknight.ui.theme.BoardStyle
import io.github.saravanaa2411.kuttyknight.ui.theme.ThemePreview
import io.github.saravanaa2411.kuttyknight.ui.theme.ThemeStyle

/**
 * The Settings screen. Every row is written from the [SettingsUiState], so the screen itself
 * holds no text and no stored value.
 *
 * The whole screen scrolls: at Extra large text, or in landscape, some rows do not fit.
 * [version] and [settings] are the only things the screen does not read from the settings.
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    version: String,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onModeSelected: (AppMode) -> Unit = {},
    onThemeSelected: (AppTheme) -> Unit = {},
    onBoardStyleSelected: (AppBoardStyle) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    val darkPreview = when (state.theme) {
        AppTheme.LIGHT -> false
        AppTheme.DARK -> true
        AppTheme.FOLLOW_PHONE -> isSystemInDarkTheme()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onBack) {
                Text(stringResource(R.string.back))
            }
        }

        SectionTitle(R.string.settings_mode)
        ModeChoiceRow(
            selected = state.mode,
            darkTheme = darkPreview,
            onSelect = { mode ->
                viewModel.onModeChange(mode)
                onModeSelected(mode)
            },
        )

        SectionTitle(R.string.settings_theme)
        ChoiceRow(
            options = AppTheme.entries,
            selected = state.theme,
            label = { theme -> stringResource(theme.labelRes()) },
            onSelect = { theme ->
                viewModel.onThemeChange(theme)
                onThemeSelected(theme)
            },
        )

        SectionTitle(R.string.settings_board)
        BoardStylePicker(
            selected = state.boardStyle,
            style = if (state.mode == AppMode.KIDS) ThemeStyle.KIDS else ThemeStyle.ADULT,
            darkTheme = darkPreview,
            onSelect = { style ->
                viewModel.onBoardStyleChange(style)
                onBoardStyleSelected(style)
            },
        )

        SwitchRow(
            label = stringResource(R.string.settings_sound),
            checked = state.soundEnabled,
            onChange = viewModel::onSoundEnabledChange,
        )

        SectionTitle(R.string.settings_sound_volume)
        ChoiceRow(
            options = SoundVolume.entries,
            selected = state.soundVolume,
            enabled = state.soundEnabled,
            label = { volume -> stringResource(volume.labelRes()) },
            onSelect = viewModel::onSoundVolumeChange,
        )

        SwitchRow(
            label = stringResource(R.string.settings_vibration),
            checked = state.hapticsEnabled,
            onChange = viewModel::onHapticsEnabledChange,
        )
        SwitchRow(
            label = stringResource(R.string.settings_hints),
            checked = state.hintsEnabled,
            onChange = viewModel::onHintsEnabledChange,
        )
        SwitchRow(
            label = stringResource(R.string.settings_bot_chat),
            description = modeString(
                state.mode,
                R.string.settings_bot_chat_description_kids,
                R.string.settings_bot_chat_description_adult,
            ),
            checked = state.botChatEnabled,
            onChange = viewModel::onBotChatEnabledChange,
        )

        SectionTitle(R.string.settings_text_size)
        ChoiceRow(
            options = AppTextSize.entries,
            selected = state.textSize,
            label = { size -> stringResource(size.labelRes()) },
            onSelect = viewModel::onTextSizeChange,
        )

        SwitchRow(
            label = stringResource(R.string.settings_coordinates),
            checked = state.showCoordinates,
            onChange = viewModel::onShowCoordinatesChange,
        )

        HorizontalDivider()

        SectionTitle(R.string.settings_about)
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(R.string.about_tagline),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(R.string.about_version, version),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(R.string.about_license),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(R.string.about_repo),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(R.string.about_offline),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** Two clear mode cards with a small live preview. A tap applies the mode at once. */
@Composable
private fun ModeChoiceRow(
    selected: AppMode,
    darkTheme: Boolean,
    onSelect: (AppMode) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        for (mode in AppMode.entries) {
            val isSelected = mode == selected
            val shape = MaterialTheme.shapes.medium
            val style = if (mode == AppMode.KIDS) ThemeStyle.KIDS else ThemeStyle.ADULT
            val background = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            }
            val content = if (isSelected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(background)
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        shape = shape,
                    )
                    .selectable(selected = isSelected, role = Role.RadioButton) { onSelect(mode) }
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ThemePreview(
                    style = style,
                    darkTheme = darkTheme,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(
                        if (mode == AppMode.KIDS) {
                            R.string.settings_mode_kids
                        } else {
                            R.string.settings_mode_adult
                        },
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = content,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(
                        if (mode == AppMode.KIDS) {
                            R.string.mode_kids_card_body
                        } else {
                            R.string.mode_adult_card_body
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = content,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(id: Int) {
    Text(
        text = stringResource(id),
        style = MaterialTheme.typography.titleMedium,
    )
}

/** Four flat board styles in two rows of two cards. Each card shows a small live board. */
@Composable
private fun BoardStylePicker(
    selected: AppBoardStyle,
    style: ThemeStyle,
    darkTheme: Boolean,
    onSelect: (AppBoardStyle) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (row in AppBoardStyle.entries.chunked(2)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for (option in row) {
                    BoardStyleCard(
                        option = option,
                        selected = option == selected,
                        style = style,
                        darkTheme = darkTheme,
                        onSelect = onSelect,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun BoardStyleCard(
    option: AppBoardStyle,
    selected: Boolean,
    style: ThemeStyle,
    darkTheme: Boolean,
    onSelect: (AppBoardStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.medium
    val background = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val content = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Column(
        modifier = modifier
            .clip(shape)
            .background(background)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = shape,
            )
            .selectable(selected = selected, role = Role.RadioButton) { onSelect(option) }
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ThemePreview(
            style = style,
            darkTheme = darkTheme,
            boardStyle = option.boardStyle(),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = stringResource(option.labelRes()),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = content,
            textAlign = TextAlign.Center,
        )
    }
}

/** One row of choices, for example Low, Medium and High. */
@Composable
private fun <T> ChoiceRow(
    options: List<T>,
    selected: T,
    enabled: Boolean = true,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (option in options) {
            FilterChip(
                selected = option == selected,
                onClick = { if (enabled) onSelect(option) },
                enabled = enabled,
                label = { Text(label(option)) },
            )
        }
    }
}

/** A label on the left and a switch on the right, with a large touch target. */
@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    description: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private fun SoundVolume.labelRes(): Int = when (this) {
    SoundVolume.LOW -> R.string.volume_low
    SoundVolume.MEDIUM -> R.string.volume_medium
    SoundVolume.HIGH -> R.string.volume_high
}

private fun AppBoardStyle.boardStyle(): BoardStyle = when (this) {
    AppBoardStyle.CLASSIC -> BoardStyle.CLASSIC
    AppBoardStyle.WARM -> BoardStyle.WARM
    AppBoardStyle.OCEAN -> BoardStyle.OCEAN
    AppBoardStyle.HIGH_CONTRAST -> BoardStyle.HIGH_CONTRAST
}

private fun AppBoardStyle.labelRes(): Int = when (this) {
    AppBoardStyle.CLASSIC -> R.string.board_classic
    AppBoardStyle.WARM -> R.string.board_warm
    AppBoardStyle.OCEAN -> R.string.board_ocean
    AppBoardStyle.HIGH_CONTRAST -> R.string.board_high_contrast
}

private fun AppTheme.labelRes(): Int = when (this) {
    AppTheme.LIGHT -> R.string.settings_theme_light
    AppTheme.DARK -> R.string.settings_theme_dark
    AppTheme.FOLLOW_PHONE -> R.string.settings_theme_follow_phone
}

private fun AppTextSize.labelRes(): Int = when (this) {
    AppTextSize.SMALL -> R.string.text_small
    AppTextSize.NORMAL -> R.string.text_normal
    AppTextSize.LARGE -> R.string.text_large
    AppTextSize.EXTRA_LARGE -> R.string.text_extra_large
}

/** The first launch: pick Kids or Adult. There is no other way forward. */
@Composable
fun ModeChoiceScreen(
    onChoose: (AppMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.mode_choice_title),
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            text = stringResource(R.string.mode_choice_subtitle),
            style = MaterialTheme.typography.bodyLarge,
        )
        ModeCard(
            title = stringResource(R.string.mode_kids_card_title),
            body = stringResource(R.string.mode_kids_card_body),
            onClick = { onChoose(AppMode.KIDS) },
        )
        ModeCard(
            title = stringResource(R.string.mode_adult_card_title),
            body = stringResource(R.string.mode_adult_card_body),
            onClick = { onChoose(AppMode.ADULT) },
        )
    }
}

/** One big card of the first launch. The whole card is the touch target. */
@Composable
private fun ModeCard(title: String, body: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.headlineSmall)
            Text(text = body, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
