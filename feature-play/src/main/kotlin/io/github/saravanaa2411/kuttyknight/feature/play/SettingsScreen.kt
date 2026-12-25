package io.github.saravanaa2411.kuttyknight.feature.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppMode
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppTextSize
import io.github.saravanaa2411.kuttyknight.core.data.settings.SoundVolume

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
) {
    val state by viewModel.uiState.collectAsState()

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
        ChoiceRow(
            options = AppMode.entries,
            selected = state.mode,
            label = { mode ->
                stringResource(
                    if (mode == AppMode.KIDS) R.string.settings_mode_kids else R.string.settings_mode_adult,
                )
            },
            onSelect = viewModel::onModeChange,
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

@Composable
private fun SectionTitle(id: Int) {
    Text(
        text = stringResource(id),
        style = MaterialTheme.typography.titleMedium,
    )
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
