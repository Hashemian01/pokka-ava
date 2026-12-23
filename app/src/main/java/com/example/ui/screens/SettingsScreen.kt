package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppThemeMode
import com.example.data.BundledFileInfo
import com.example.data.OutputMode
import com.example.data.PokkaParameters
import com.example.data.PokkaSettings
import com.example.ui.components.PokkaParameterSlider
import com.example.ui.components.SectionHeaderRow
import com.example.ui.theme.MonoReadoutStyle
import java.util.Locale
import kotlin.random.Random

@Composable
fun SettingsScreen(
    settings: PokkaSettings,
    bundledFiles: List<BundledFileInfo>,
    onPickSaveFolder: () -> Unit,
    onResetSaveFolder: () -> Unit,
    onOpenSystemTtsSettings: () -> Unit,
    onUpdateFilenamePrefix: (String) -> Unit,
    onUpdateOutputMode: (OutputMode) -> Unit,
    onUpdateParameters: (PokkaParameters) -> Unit,
    onResetParameters: () -> Unit,
    onUpdateTextFlags: (
        stripEmojis: Boolean?,
        dictionaryEnabled: Boolean?,
    ) -> Unit,
    onUpdateTheme: (AppThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var prefixDraft by remember(settings.filenamePrefix) { mutableStateOf(settings.filenamePrefix) }
    var seedDraft by remember(settings.parameters.seed) { mutableStateOf(settings.parameters.seed.toString()) }
    var showAboutDialog by remember { mutableStateOf(false) }
    val p = settings.parameters

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        // 1. Default Output Save Location
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.settings_save_location_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "مسیر فعال:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = settings.defaultSaveDisplayName,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onPickSaveFolder,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_choose_folder_button"),
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.settings_choose_folder))
                        }
                        OutlinedButton(
                            onClick = onResetSaveFolder,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("settings_reset_folder_button"),
                        ) {
                            Text(stringResource(R.string.settings_reset_folder))
                        }
                    }

                    OutlinedTextField(
                        value = prefixDraft,
                        onValueChange = {
                            prefixDraft = it
                            onUpdateFilenamePrefix(it)
                        },
                        label = { Text(stringResource(R.string.settings_filename_prefix)) },
                        supportingText = {
                            Text(
                                text = "نمونه نام: ${prefixDraft.ifBlank { "pokka_mini_fa" }}_fa_20261222_193000.wav",
                                style = MonoReadoutStyle,
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Text(
                        text = stringResource(R.string.studio_mode_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutputMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.outputMode == mode,
                                onClick = { onUpdateOutputMode(mode) },
                                label = { Text(mode.labelFa) },
                            )
                        }
                    }
                }
            }
        }

        // 1b. Android System Default TTS Engine Integration
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RecordVoiceOver,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.settings_system_tts_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings_system_tts_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onOpenSystemTtsSettings,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_open_system_tts_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_open_system_tts))
                    }
                }
            }
        }

        // 2. Real pokka-core GenParams matching pokka-mini-1.0-q8/config.json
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
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SectionHeaderRow(
                        titleFa = stringResource(R.string.settings_model_params_title),
                        subtitleFa = "متصل به struct GenParams در pokka-core (Rust)",
                        trailing = {
                            TextButton(
                                onClick = onResetParameters,
                                modifier = Modifier.testTag("settings_reset_params_button"),
                            ) {
                                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("پیش‌فرض")
                            }
                        },
                    )

                    PokkaParameterSlider(
                        titleFa = "دمای تولید",
                        keyEn = "temp",
                        descriptionFa = "تنوع لحن گفتار در flow head (پیش‌فرض config.json برابر 0.30).",
                        valueText = String.format(Locale.US, "%.2f", p.temp),
                        value = p.temp,
                        valueRange = 0.0f..1.5f,
                        onValueChange = { onUpdateParameters(p.copy(temp = it)) },
                    )

                    PokkaParameterSlider(
                        titleFa = "آستانه پایان گفتار",
                        keyEn = "eos_threshold",
                        descriptionFa = "تشخیص پایان جمله توسط out_eos (پیش‌فرض -4.0).",
                        valueText = String.format(Locale.US, "%.1f", p.eosThreshold),
                        value = p.eosThreshold,
                        valueRange = -6.0f..0.0f,
                        onValueChange = { onUpdateParameters(p.copy(eosThreshold = it)) },
                    )

                    PokkaParameterSlider(
                        titleFa = "گام‌های ادامه پس از EOS",
                        keyEn = "steps_after_eos",
                        descriptionFa = "تعداد فریم‌های اضافه پس از تشخیص پایان جمله (پیش‌فرض 2).",
                        valueText = "${p.stepsAfterEos}",
                        value = p.stepsAfterEos.toFloat(),
                        valueRange = 0f..10f,
                        steps = 9,
                        onValueChange = { onUpdateParameters(p.copy(stepsAfterEos = it.toInt())) },
                    )

                    PokkaParameterSlider(
                        titleFa = "حداقل گام پیش از EOS",
                        keyEn = "min_steps_before_eos",
                        descriptionFa = "از قطع شدن زودهنگام جملات کوتاه جلوگیری می‌کند (پیش‌فرض 6).",
                        valueText = "${p.minStepsBeforeEos}",
                        value = p.minStepsBeforeEos.toFloat(),
                        valueRange = 1f..30f,
                        steps = 28,
                        onValueChange = { onUpdateParameters(p.copy(minStepsBeforeEos = it.toInt())) },
                    )

                    PokkaParameterSlider(
                        titleFa = "حداکثر گام در هر بخش",
                        keyEn = "max_steps",
                        descriptionFa = "سقف تعداد فریم تولیدی برای هر جمله (پیش‌فرض 300).",
                        valueText = "${p.maxSteps}",
                        value = p.maxSteps.toFloat(),
                        valueRange = 64f..800f,
                        onValueChange = { onUpdateParameters(p.copy(maxSteps = it.toInt())) },
                    )

                    PokkaParameterSlider(
                        titleFa = "فریم در هر قطعه استریم",
                        keyEn = "chunk_frames",
                        descriptionFa = "پیش‌فرض رسمی mimi_chunk_frames = 4.",
                        valueText = "${p.chunkFrames}",
                        value = p.chunkFrames.toFloat(),
                        valueRange = 1f..8f,
                        steps = 6,
                        onValueChange = { onUpdateParameters(p.copy(chunkFrames = it.toInt())) },
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = seedDraft,
                            onValueChange = { raw ->
                                seedDraft = raw.filter { it.isDigit() }.take(12)
                                seedDraft.toLongOrNull()?.let { onUpdateParameters(p.copy(seed = it)) }
                            },
                            label = { Text("بذر تصادفی (seed)") },
                            singleLine = true,
                            textStyle = MonoReadoutStyle,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                val next = Random.nextInt(1, 99999).toLong()
                                seedDraft = next.toString()
                                onUpdateParameters(p.copy(seed = next))
                            },
                        ) {
                            Icon(Icons.Rounded.Casino, contentDescription = "seed تصادفی")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    PokkaParameterSlider(
                        titleFa = "سرعت پخش استریم (سمت پخش‌کننده)",
                        keyEn = "AudioTrack PlaybackParams.speed",
                        descriptionFa = "فقط روی پخش زنده اعمال می‌شود و خروجی استاندارد WAV ۲۴kHz را تغییر نمی‌دهد.",
                        valueText = String.format(Locale.US, "%.2fx", p.playbackSpeed),
                        value = p.playbackSpeed,
                        valueRange = 0.5f..2.0f,
                        onValueChange = { onUpdateParameters(p.copy(playbackSpeed = it)) },
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "ثابت‌های معماری داخل config.json",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "version=pokka-mini-1.0-q8 • sample_rate=24000 Hz • cfg_coef=1.0 • lsd_decode_steps=1 • d_model=640 • layers=12 • flow_depth=6 • has_mimi=false",
                                style = MonoReadoutStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // 3. Text Preprocessing
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_text_processing_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    SettingsSwitchRow(
                        title = "حذف ایموجی و نمادهای اضافی",
                        subtitle = "پیش از ارسال متن به PokkaFrontend حذف می‌شوند.",
                        checked = settings.stripEmojisAndSymbols,
                        onCheckedChange = { onUpdateTextFlags(it, null) },
                    )
                    SettingsSwitchRow(
                        title = "اعمال واژه‌نامه تلفظ اختصاصی",
                        subtitle = "جایگزینی واژه‌های تعریف‌شده در تب واژه‌نامه پیش از توکنایز.",
                        checked = settings.dictionaryEnabled,
                        onCheckedChange = { onUpdateTextFlags(null, it) },
                    )
                }
            }
        }

        // 4. Theme Selector
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = stringResource(R.string.settings_theme_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(AppThemeMode.LIGHT, AppThemeMode.DARK).forEach { mode ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = { onUpdateTheme(mode) },
                                    label = { Text(mode.labelFa) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(AppThemeMode.HIGH_CONTRAST, AppThemeMode.SYSTEM).forEach { mode ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = { onUpdateTheme(mode) },
                                    label = { Text(mode.labelFa) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. About Pokka Ava (opens dialog with bundle inventory & attribution)
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAboutDialog = true }
                    .testTag("settings_about_button"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_about_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "محتویات بسته داخلی، مجوزها و منابع",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text(stringResource(R.string.settings_about_title)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "قدرت‌گرفته از موتور رسمی bgub/pokka (نسخه pokka-mini-1.0-q8، runtime خالص Rust — مجوز Apache-2.0) و صدای فارسی Mana-TTS (CC0-1.0). با پشتیبانی از سرویس استاندارد TextToSpeechService اندروید و بدون نیاز به اینترنت.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Text(
                        text = stringResource(R.string.settings_model_bundle_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "تمام وزن‌های مدل، وکودر Pokka Vocos Q8، توکنایزر، دیکشنری‌های frontend، ۳۰ صدای داخلی و کتابخانه بومی libpokka_jni.so درون همین APK بسته‌بندی شده‌اند (بخش Mimi Encoder برای کاهش حجم حذف شده است).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    bundledFiles.forEach { file ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = file.relativePath,
                                        style = MonoReadoutStyle.copy(fontWeight = FontWeight.Bold),
                                    )
                                    Text(
                                        text = file.roleFa,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = file.sizeLabel,
                                        style = MonoReadoutStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Icon(
                                        imageVector = if (file.present) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                        contentDescription = if (file.present) "موجود" else "ناموجود",
                                        tint = if (file.present) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showAboutDialog = false },
                    modifier = Modifier.testTag("settings_about_close_button"),
                ) {
                    Text("بستن")
                }
            },
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
