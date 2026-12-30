package ru.yarsu.mobileai.ui.camera

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.yarsu.mobileai.ml.Prediction
import ru.yarsu.mobileai.ui.formatFps
import ru.yarsu.mobileai.ui.formatMs
import ru.yarsu.mobileai.ui.formatPercent
import ru.yarsu.mobileai.ui.theme.AccentCyan
import ru.yarsu.mobileai.ui.theme.AccentEmerald
import ru.yarsu.mobileai.ui.theme.DarkSurfaceContainer
import ru.yarsu.mobileai.ui.theme.MonoSmallStyle
import ru.yarsu.mobileai.vm.ClassifierUiState
import ru.yarsu.mobileai.vm.LiveState

@Composable
internal fun CameraTopPanel(
    state: ClassifierUiState,
    live: LiveState?,
    isDarkTheme: Boolean,
    showThemeToggle: Boolean = true,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillBg = DarkSurfaceContainer.copy(alpha = 0.85f)
    val pillBorder = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
    val activeLabel = state.personalModel?.displayName
        ?: "${state.spec.family.displayName} · ${state.spec.precision.displayName}"

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OverlayCircleButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Назад к выбору модели",
                background = pillBg,
                border = pillBorder,
                onClick = onBack,
            )

            Surface(
                shape = CircleShape,
                color = pillBg,
                border = pillBorder,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(horizontal = 8.dp)
                    .clickable(onClick = onOpenSettings),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (state.ready) AccentEmerald else Color.Gray),
                    )
                    Text(
                        text = activeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (showThemeToggle) {
                OverlayCircleButton(
                    icon = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                    contentDescription = "Переключить тему",
                    background = pillBg,
                    border = pillBorder,
                    onClick = onToggleTheme,
                )
            } else {
                Spacer(Modifier.size(44.dp))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = pillBg,
                border = pillBorder,
                modifier = Modifier.clickable(onClick = onOpenSettings),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Filled.DeveloperBoard,
                        contentDescription = null,
                        tint = AccentCyan,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = buildString {
                            append(state.actualAccelerator.displayName)
                            if (state.loading) append(" · загрузка…")
                        },
                        style = MonoSmallStyle,
                        color = Color.White,
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = pillBg,
                border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.55f)),
            ) {
                val telemetry = when {
                    state.videoMode && live != null -> "${formatFps(live.fps)} · ${formatMs(live.latencyMs)}"
                    state.photoResult != null -> formatMs(state.photoResult.latencyMs)
                    else -> "LiteRT · Готово"
                }
                Text(
                    text = telemetry,
                    style = MonoSmallStyle,
                    color = AccentCyan,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun OverlayCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    background: Color,
    border: BorderStroke,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = background,
        border = border,
        modifier = Modifier
            .size(40.dp)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun CameraBottomPanel(
    state: ClassifierUiState,
    live: LiveState?,
    onToggleVideoMode: () -> Unit,
    onClearMessages: () -> Unit,
    onClearPhoto: () -> Unit,
    onPickPhoto: () -> Unit,
    onCapture: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        state.notice?.let { notice ->
            MessageCard(
                text = notice,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                onDismiss = onClearMessages,
            )
        }
        state.error?.let { error ->
            MessageCard(
                text = error,
                color = MaterialTheme.colorScheme.errorContainer,
                onDismiss = onClearMessages,
            )
        }
        state.photoResult?.let { result ->
            ClassificationCard(result = result, onClose = onClearPhoto)
        }

        if (state.loading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp)),
                color = AccentCyan,
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.videoMode) {
                    LivePredictionsSection(predictions = live?.predictions.orEmpty())
                }

                VideoModeSwitch(
                    checked = state.videoMode,
                    enabled = state.ready,
                    onToggle = onToggleVideoMode,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalIconButton(
                        onClick = onPickPhoto,
                        enabled = !state.analyzing,
                        modifier = Modifier.size(48.dp),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = "Выбрать из галереи")
                    }

                    FilledIconButton(
                        onClick = onCapture,
                        enabled = state.ready && !state.analyzing,
                        modifier = Modifier.size(76.dp),
                        shape = CircleShape,
                    ) {
                        Icon(
                            Icons.Filled.PhotoCamera,
                            contentDescription = "Сделать снимок",
                            modifier = Modifier.size(32.dp),
                        )
                    }

                    FilledTonalIconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(48.dp),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = "Быстрые настройки")
                    }
                }
            }
        }
    }
}

@Composable
private fun LivePredictionsSection(predictions: List<Prediction>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Топ-5 классов",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "Офлайн · LiteRT",
            style = MonoSmallStyle,
            color = MaterialTheme.colorScheme.secondary,
        )
    }

    if (predictions.isEmpty()) {
        Text(
            text = "Наведите камеру на объект…",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        predictions.take(5).forEachIndexed { idx, pred ->
            val barColor = when (idx) {
                0 -> AccentEmerald
                1 -> AccentCyan
                2 -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outline
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = pred.label,
                        style = if (idx == 0) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                    )
                    Text(
                        text = formatPercent(pred.confidence),
                        style = MonoSmallStyle,
                        color = if (idx == 0) AccentEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LinearProgressIndicator(
                    progress = { pred.confidence.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (idx == 0) 6.dp else 4.dp)
                        .clip(CircleShape),
                    color = barColor,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                )
            }
        }
    }
}

@Composable
private fun VideoModeSwitch(
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Filled.Videocam,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Видеорежим · окно 3 сек",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = { if (enabled) onToggle() },
                enabled = enabled,
            )
        }
    }
}

@Composable
internal fun CameraPermissionPanel(
    onRequest: () -> Unit,
    onSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Filled.PhotoCamera,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Нужен доступ к камере",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Приложение классифицирует изображения с камеры и из галереи. " +
                "Доступ используется только для съёмки.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        OutlinedButton(onClick = onRequest) {
            Text("Разрешить доступ")
        }
        TextButton(onClick = onSettings) {
            Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Настройки приложения")
        }
    }
}
