package ru.yarsu.mobileai.ui.models

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.yarsu.mobileai.ml.ModelCatalog
import ru.yarsu.mobileai.ml.ModelFamily
import ru.yarsu.mobileai.ml.ModelSpec
import ru.yarsu.mobileai.ml.PersonalModel
import ru.yarsu.mobileai.ml.Precision
import ru.yarsu.mobileai.ui.formatMb
import ru.yarsu.mobileai.ui.theme.AccentEmerald
import ru.yarsu.mobileai.ui.theme.MonoSmallStyle
import ru.yarsu.mobileai.ui.tr

internal val ModelFamily.paramTag: String
    get() = when (this) {
        ModelFamily.MOBILENET_V3_SMALL -> "2.5M"
        ModelFamily.MOBILENET_V3_LARGE -> "5.4M"
        ModelFamily.MOBILENET_V2 -> "3.5M"
        ModelFamily.RESNET50_V2 -> "25.6M"
        ModelFamily.CONVNEXT_V2_LARGE -> "198M"
        ModelFamily.MOBILENET_V4_SMALL -> "3.8M"
        ModelFamily.MOBILENET_V4_MEDIUM -> "9.7M"
        ModelFamily.STARNET_S1 -> "2.9M"
        ModelFamily.STARNET_S2 -> "3.7M"
        ModelFamily.STARNET_S3 -> "5.8M"
        ModelFamily.STARNET_S4 -> "7.5M"
        ModelFamily.UNIREPLKNET_A -> "4.4M"
        ModelFamily.UNIREPLKNET_F -> "6.2M"
        ModelFamily.UNIREPLKNET_P -> "10.7M"
        ModelFamily.UNIREPLKNET_N -> "18.3M"
        ModelFamily.UNIREPLKNET_T -> "31M"
        ModelFamily.UNIREPLKNET_S -> "56M"
    }

@Composable
internal fun NavigationGroupCard(
    title: String,
    description: String,
    badgeText: String,
    anyInstalled: Boolean,
    isFeatured: Boolean = false,
    onClick: () -> Unit,
) {
    val containerColor = if (anyInstalled) {
        MaterialTheme.colorScheme.surfaceContainerLowest
    } else {
        MaterialTheme.colorScheme.error.copy(alpha = 0.08f)
    }
    val borderColor = when {
        !anyInstalled -> MaterialTheme.colorScheme.error.copy(alpha = 0.40f)
        isFeatured -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(width = 1.dp, color = borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Открыть",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                )
                Surface(
                    shape = CircleShape,
                    color = if (anyInstalled) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                    },
                ) {
                    Text(
                        text = badgeText,
                        style = MonoSmallStyle,
                        color = if (anyInstalled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun ModelFamilyCard(
    family: ModelFamily,
    fp32SizeBytes: Long,
    installedMap: Map<ModelSpec, Boolean>,
    onPrecisionClick: (ModelSpec, Boolean) -> Unit,
    onPrecisionLongClick: (ModelSpec, Boolean) -> Unit,
) {
    val isFeatured = family == ModelFamily.CONVNEXT_V2_LARGE
    val familyPrecisions = ModelCatalog.precisionsFor(family)
    val anyInstalled = familyPrecisions.any { precision ->
        installedMap[ModelCatalog.spec(family, precision)] == true
    }
    val sizeTag = if (fp32SizeBytes > 0L) {
        "${family.paramTag} · ${formatMb(fp32SizeBytes)}"
    } else {
        family.paramTag
    }

    val containerColor = if (anyInstalled) {
        MaterialTheme.colorScheme.surfaceContainerLowest
    } else {
        MaterialTheme.colorScheme.error.copy(alpha = 0.08f)
    }
    val borderColor = when {
        !anyInstalled -> MaterialTheme.colorScheme.error.copy(alpha = 0.40f)
        isFeatured -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(width = 1.dp, color = borderColor),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = family.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = family.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (anyInstalled) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                        },
                    ) {
                        Text(
                            text = sizeTag,
                            style = MonoSmallStyle,
                            color = if (anyInstalled) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                familyPrecisions.forEach { precision ->
                    val spec = ModelCatalog.spec(family, precision)
                    val isInstalled = installedMap[spec] == true
                    val isHighlight = isInstalled &&
                        precision == Precision.INT8 &&
                        family == ModelFamily.MOBILENET_V3_SMALL

                    PrecisionPill(
                        label = precision.displayName,
                        isInstalled = isInstalled,
                        isHighlight = isHighlight,
                        onClick = { onPrecisionClick(spec, isInstalled) },
                        onLongClick = { onPrecisionLongClick(spec, isInstalled) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PrecisionPill(
    label: String,
    isInstalled: Boolean,
    isHighlight: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val background = when {
        !isInstalled -> MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
        isHighlight -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val border = when {
        !isInstalled -> BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
        isHighlight -> null
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    val textColor = when {
        !isInstalled -> MaterialTheme.colorScheme.error
        isHighlight -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        shape = CircleShape,
        color = background,
        border = border,
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Text(
            text = label,
            style = MonoSmallStyle,
            color = textColor,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun QuantizationOptionCard(
    spec: ModelSpec,
    sizeBytes: Long,
    isInstalled: Boolean,
    isHighlight: Boolean = false,
    onClick: () -> Unit,
    onManageClick: (() -> Unit)? = null,
) {
    val containerColor = when {
        !isInstalled -> MaterialTheme.colorScheme.error.copy(alpha = 0.08f)
        isHighlight -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val borderColor = when {
        !isInstalled -> MaterialTheme.colorScheme.error.copy(alpha = 0.40f)
        isHighlight -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    val localizedNote = when (spec.precision) {
        Precision.FP32 -> tr("Без квантизации", "No quantization (float32)")
        Precision.FP16 -> tr("Веса в float16", "Float16 weights")
        Precision.INT8 -> tr("Full integer, калибровка", "Full integer, calibrated")
        Precision.DRQ -> tr("Динамическая квантизация", "Dynamic range quantization")
        Precision.INT4_KL -> tr("Смешанная 4-бит + 8-бит", "Mixed 4-bit + 8-bit")
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = { if (isInstalled) onManageClick?.invoke() else onClick() },
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(width = if (isHighlight && isInstalled) 2.dp else 1.dp, color = borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = spec.precision.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isInstalled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (isInstalled) {
                            AccentEmerald.copy(alpha = 0.15f)
                        } else {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                        },
                    ) {
                        Text(
                            text = if (isInstalled) tr("Скачана", "Installed") else tr("Не скачана", "Not installed"),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isInstalled) AccentEmerald else MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = localizedNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (sizeBytes > 0L) {
                    Surface(
                        shape = CircleShape,
                        color = if (isInstalled) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                        },
                    ) {
                        Text(
                            text = formatMb(sizeBytes),
                            style = MonoSmallStyle,
                            color = if (isInstalled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                if (isInstalled && onManageClick != null) {
                    IconButton(onClick = onManageClick) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = tr("Управление", "Manage"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Icon(
                        imageVector = if (isInstalled) Icons.Filled.PlayArrow else Icons.Filled.Download,
                        contentDescription = null,
                        tint = if (isInstalled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
internal fun PersonalModelCard(
    model: PersonalModel,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = model.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Surface(
                        shape = CircleShape,
                        color = AccentEmerald.copy(alpha = 0.15f),
                    ) {
                        Text(
                            text = if (model.trained) "Дообучена" else "Черновик",
                            style = MaterialTheme.typography.labelSmall,
                            color = AccentEmerald,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = "${model.sourceModel.displayName} · Классов: ${model.numClasses}",
                    style = MonoSmallStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "Удалить модель",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
