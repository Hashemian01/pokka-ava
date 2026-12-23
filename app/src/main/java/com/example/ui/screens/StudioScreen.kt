package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppThemeMode
import com.example.data.DefaultSamplePrompts
import com.example.data.PokkaGenStats
import com.example.data.PokkaParameters
import com.example.data.PokkaSettings
import com.example.data.PokkaVoicePreset
import com.example.tts.EngineAvailability
import com.example.tts.SynthesisUiState
import com.example.ui.components.AudioWaveformVisualizer
import com.example.ui.components.BrandLogoBadge
import com.example.ui.components.EngineStatusPill
import com.example.ui.components.PokkaParameterSlider
import com.example.ui.components.SectionHeaderRow
import com.example.ui.theme.MonoReadoutStyle
import java.util.Locale

@Composable
fun StudioScreen(
    editorText: String,
    normalizedPreview: String,
    settings: PokkaSettings,
    voices: List<PokkaVoicePreset>,
    synthesisState: SynthesisUiState,
    engineAvailability: EngineAvailability,
    activeEngineLabel: String,
    lastStats: PokkaGenStats?,
    onTextChange: (String) -> Unit,
    onSelectVoice: (String) -> Unit,
    onUpdateParams: (PokkaParameters) -> Unit,
    onStreamPlay: () -> Unit,
    onSaveWav: () -> Unit,
    onStop: () -> Unit,
    onDismissError: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current
    var showQuickParams by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }

    val isReady = engineAvailability is EngineAvailability.Ready
    val isStreaming = synthesisState is SynthesisUiState.Streaming
    val isSynthesizing = synthesisState is SynthesisUiState.SynthesizingFile
    val isPlayingFile = synthesisState is SynthesisUiState.PlayingFile
    val isBusy = isStreaming || isSynthesizing || isPlayingFile
    val wordCount = remember(editorText) {
        editorText.trim().split(Regex("\\s+")).count { it.isNotBlank() }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Hero Header Card
        item {
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (settings.themeMode != AppThemeMode.HIGH_CONTRAST) {
                        Image(
                            painter = painterResource(id = R.drawable.hero_studio_wave),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .matchParentSize()
                                .alpha(if (settings.themeMode == AppThemeMode.DARK) 0.14f else 0.50f),
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.35f),
                                            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.90f),
                                        ),
                                    ),
                                ),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                BrandLogoBadge()
                                Column {
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.app_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            FilledTonalIconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("studio_settings_shortcut"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = stringResource(R.string.nav_settings),
                                )
                            }
                        }

                        EngineStatusPill(
                            availability = engineAvailability,
                            label = activeEngineLabel,
                            isActiveAudio = isBusy,
                        )

                        // First-launch offline unpacking / loading progress bar
                        when (engineAvailability) {
                            is EngineAvailability.Unpacking -> {
                                LinearProgressIndicator(
                                    progress = { engineAvailability.progress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            is EngineAvailability.LoadingWeights -> {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            is EngineAvailability.Failed -> {
                                Text(
                                    text = engineAvailability.messageFa,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            is EngineAvailability.Ready -> Unit
                        }
                    }
                }
            }
        }

        // Error banner
        if (synthesisState is SynthesisUiState.Error) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = synthesisState.messageFa,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onDismissError) {
                            Text("باشه", color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }
        }

        // Text Composer Card
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.studio_input_label),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    clipboard.getText()?.text?.takeIf { it.isNotBlank() }?.let(onTextChange)
                                },
                                modifier = Modifier.testTag("studio_paste_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = stringResource(R.string.cd_paste_text),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            IconButton(
                                onClick = { onTextChange("") },
                                enabled = editorText.isNotEmpty(),
                                modifier = Modifier.testTag("studio_clear_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = stringResource(R.string.cd_clear_text),
                                    tint = if (editorText.isNotEmpty()) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = editorText,
                        onValueChange = onTextChange,
                        placeholder = { Text(stringResource(R.string.studio_input_hint)) },
                        textStyle = MaterialTheme.typography.bodyLarge,
                        minLines = 4,
                        maxLines = 9,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.45f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.3f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_text_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "$wordCount کلمه • ${editorText.length} نویسه",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { showPreview = !showPreview }) {
                            Text(if (showPreview) "بستن پیش‌نمایش" else "پیش‌نمایش Pokka Frontend")
                        }
                    }

                    AnimatedVisibility(visible = showPreview) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = stringResource(R.string.studio_preview_normalized),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = normalizedPreview.ifBlank { "—" },
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick Sample Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.studio_samples_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DefaultSamplePrompts, key = { it.id }) { sample ->
                        FilterChip(
                            selected = editorText.trim() == sample.text.trim(),
                            onClick = {
                                onTextChange(sample.text)
                                onSelectVoice(sample.voiceId)
                            },
                            label = { Text(sample.titleFa) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                        )
                    }
                }
            }
        }

        // All 30 Built-in Official Pokka Mini Voices
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeaderRow(
                    titleFa = stringResource(R.string.studio_voice_section),
                    subtitleFa = "${voices.size} صدای رسمی داخلی درون APK (شامل fa / Mana-TTS)",
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(voices, key = { it.id }) { voice ->
                        VoicePresetCard(
                            voice = voice,
                            selected = settings.selectedVoiceId == voice.id,
                            onClick = { onSelectVoice(voice.id) },
                        )
                    }
                }
            }
        }

        // Streaming Waveform & Dual Actions Card
        item {
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                border = BorderStroke(
                    1.dp,
                    if (isBusy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AudioWaveformVisualizer(isActive = isBusy)

                    val statusLine = when (synthesisState) {
                        is SynthesisUiState.Streaming ->
                            "پخش زنده Pokka Mini (بخش ${synthesisState.currentChunk} از ${synthesisState.totalChunks})"
                        is SynthesisUiState.SynthesizingFile ->
                            "تولید فایل WAV (بخش ${synthesisState.currentChunk} از ${synthesisState.totalChunks})"
                        is SynthesisUiState.PlayingFile ->
                            "پخش فایل: ${synthesisState.fileName}"
                        else -> if (isReady) stringResource(R.string.studio_ready) else activeEngineLabel
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = statusLine,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isBusy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (isSynthesizing || !isReady) {
                            Spacer(modifier = Modifier.width(8.dp))
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        }
                    }

                    if (lastStats != null && lastStats.durationS > 0.0 && !isBusy) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        ) {
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "TTFA: %.0f ms  •  Audio: %.2f s  •  RTF: %.2f  •  Steps: %d",
                                    lastStats.ttfaMs,
                                    lastStats.durationS,
                                    lastStats.rtf,
                                    lastStats.steps,
                                ),
                                style = MonoReadoutStyle,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = if (isStreaming || isPlayingFile) onStop else onStreamPlay,
                            enabled = isReady && !isSynthesizing,
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isStreaming || isPlayingFile) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            ),
                            modifier = Modifier
                                .weight(1.1f)
                                .height(56.dp)
                                .testTag("studio_stream_play_button"),
                        ) {
                            Icon(
                                imageVector = if (isStreaming || isPlayingFile) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isStreaming || isPlayingFile) {
                                    stringResource(R.string.studio_btn_stop)
                                } else {
                                    stringResource(R.string.studio_btn_play_stream)
                                },
                                maxLines = 1,
                            )
                        }

                        FilledTonalButton(
                            onClick = onSaveWav,
                            enabled = isReady && !isSynthesizing,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .testTag("studio_save_wav_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.studio_btn_save_wav), maxLines = 1)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_save_path_badge"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "محل ذخیره: ${settings.defaultSaveDisplayName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "تغییر",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }

        // Quick Real Pokka Parameters
        item {
            OutlinedCard(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Surface(
                        onClick = { showQuickParams = !showQuickParams },
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.studio_quick_params),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "temp=%.2f • eos=%.1f • chunk=%d • seed=%d",
                                        settings.parameters.temp,
                                        settings.parameters.eosThreshold,
                                        settings.parameters.chunkFrames,
                                        settings.parameters.seed,
                                    ),
                                    style = MonoReadoutStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = if (showQuickParams) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    AnimatedVisibility(visible = showQuickParams) {
                        Column(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PokkaParameterSlider(
                                titleFa = "دمای نمونه‌برداری",
                                keyEn = "temp",
                                descriptionFa = "پیش‌فرض رسمی pokka-mini-1.0-q8 برابر با 0.30 است.",
                                valueText = String.format(Locale.US, "%.2f", settings.parameters.temp),
                                value = settings.parameters.temp,
                                valueRange = 0.0f..1.5f,
                                onValueChange = { onUpdateParams(settings.parameters.copy(temp = it)) },
                            )
                            PokkaParameterSlider(
                                titleFa = "آستانه پایان گفتار",
                                keyEn = "eos_threshold",
                                descriptionFa = "پیش‌فرض رسمی -4.0؛ مقدار کمتر باعث ادامه طولانی‌تر جمله می‌شود.",
                                valueText = String.format(Locale.US, "%.1f", settings.parameters.eosThreshold),
                                value = settings.parameters.eosThreshold,
                                valueRange = -6.0f..0.0f,
                                onValueChange = { onUpdateParams(settings.parameters.copy(eosThreshold = it)) },
                            )
                            PokkaParameterSlider(
                                titleFa = "فریم در هر قطعه استریم",
                                keyEn = "chunk_frames",
                                descriptionFa = "پیش‌فرض ۴ فریم (Vocos lookahead).",
                                valueText = "${settings.parameters.chunkFrames}",
                                value = settings.parameters.chunkFrames.toFloat(),
                                valueRange = 1f..8f,
                                steps = 6,
                                onValueChange = { onUpdateParams(settings.parameters.copy(chunkFrames = it.toInt())) },
                            )
                            TextButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.align(Alignment.End),
                            ) {
                                Text("همه پارامترهای مدل در تنظیمات")
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun VoicePresetCard(
    voice: PokkaVoicePreset,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .width(178.dp)
            .semantics { contentDescription = "انتخاب صدای ${voice.displayTitleFa}" }
            .testTag("voice_card_${voice.id}"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHighest,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RecordVoiceOver,
                        contentDescription = null,
                        tint = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = voice.id.uppercase(Locale.ROOT),
                    style = MonoReadoutStyle.copy(fontWeight = FontWeight.Bold),
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = voice.displayTitleFa,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${voice.license} • ${voice.voiceFrames} frames",
                style = MonoReadoutStyle,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
