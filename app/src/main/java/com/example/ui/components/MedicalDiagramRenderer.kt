package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.domain.model.ComparisonTable
import com.example.domain.model.DiagramNodeSpec
import com.example.domain.model.FlowchartBlock
import com.example.domain.model.MedicalDiagramSpec
import java.io.File

private data class RolePalette(
    val accent: Color,
    val container: Color,
    val onContainer: Color
)

@Composable
private fun rolePaletteFor(role: String): RolePalette {
    return when (role.uppercase()) {
        "PATHOLOGY" -> RolePalette(
            accent = Color(0xFFDC2626),
            container = Color(0xFFFEE2E2),
            onContainer = Color(0xFF7F1D1D)
        )
        "VASCULAR" -> RolePalette(
            accent = Color(0xFF2563EB),
            container = Color(0xFFDBEAFE),
            onContainer = Color(0xFF1E3A8A)
        )
        "NEURAL" -> RolePalette(
            accent = Color(0xFFD97706),
            container = Color(0xFFFEF3C7),
            onContainer = Color(0xFF78350F)
        )
        "TREATMENT" -> RolePalette(
            accent = Color(0xFF7C3AED),
            container = Color(0xFFEDE9FE),
            onContainer = Color(0xFF4C1D95)
        )
        "CLINICAL", "INVESTIGATION" -> RolePalette(
            accent = Color(0xFF1D4ED8),
            container = Color(0xFFE0E7FF),
            onContainer = Color(0xFF1E3A8A)
        )
        else -> RolePalette( // ANATOMY / NORMAL
            accent = Color(0xFF0D7377),
            container = Color(0xFFCCF2EE),
            onContainer = Color(0xFF063B3D)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedicalDiagramCard(
    diagram: MedicalDiagramSpec,
    isGeneratingImage: Boolean,
    imageErrorMessage: String?,
    onGenerateIllustration: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showZoomDialog by remember { mutableStateOf(false) }
    val hasRasterImage = !diagram.localImagePath.isNullOrBlank() && File(diagram.localImagePath).exists()
    var showRasterTab by remember(hasRasterImage) { mutableStateOf(hasRasterImage) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("medical_diagram_${diagram.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(
                            text = diagram.category,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        StatusBadge(
                            text = diagram.diagramType.replace('_', ' '),
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = diagram.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                IconButton(
                    onClick = { showZoomDialog = true },
                    modifier = Modifier.testTag("diagram_zoom_${diagram.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ZoomIn,
                        contentDescription = "Zoom diagram ${diagram.title}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (hasRasterImage) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !showRasterTab,
                        onClick = { showRasterTab = false },
                        label = { Text("Labelled Schematic") }
                    )
                    FilterChip(
                        selected = showRasterTab,
                        onClick = { showRasterTab = true },
                        label = { Text("AI Textbook Plate") }
                    )
                }
            }

            val localPath = diagram.localImagePath
            if (showRasterTab && localPath != null && File(localPath).exists()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = Color.White,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    AsyncImage(
                        model = File(localPath),
                        contentDescription = diagram.title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .clip(MaterialTheme.shapes.medium),
                        contentScale = ContentScale.Fit
                    )
                }
            } else {
                DiagramBlueprintCanvas(diagram = diagram)
            }

            Text(
                text = diagram.caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (diagram.legendItems.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    diagram.legendItems.forEach { item ->
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = item,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (imageErrorMessage != null) {
                Text(
                    text = imageErrorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onGenerateIllustration,
                    enabled = !isGeneratingImage,
                    modifier = Modifier.testTag("diagram_generate_image_${diagram.id}")
                ) {
                    if (isGeneratingImage) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Rendering Plate...")
                    } else {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (hasRasterImage) "Regenerate AI Plate (Optional)" else "Render AI Plate (Optional)")
                    }
                }
            }
        }
    }

    if (showZoomDialog) {
        ZoomableDiagramDialog(
            diagram = diagram,
            showRasterImage = showRasterTab && hasRasterImage,
            onDismiss = { showZoomDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiagramBlueprintCanvas(
    diagram: MedicalDiagramSpec,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = Color(0xFFFDFEFF),
        border = BorderStroke(1.dp, Color(0xFFCBD5E1))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (diagram.diagramType == "CLASSIFICATION_TREE" && diagram.nodes.size >= 3) {
                val root = diagram.nodes.first()
                val branches = diagram.nodes.drop(1)
                DiagramNodeCard(
                    index = 1,
                    node = root,
                    modifier = Modifier.fillMaxWidth()
                )
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                ) {
                    val midX = size.width / 2f
                    drawLine(
                        color = Color(0xFF0D7377),
                        start = Offset(midX, 0f),
                        end = Offset(midX, size.height * 0.45f),
                        strokeWidth = 4f
                    )
                    drawLine(
                        color = Color(0xFF0D7377),
                        start = Offset(size.width * 0.22f, size.height * 0.45f),
                        end = Offset(size.width * 0.78f, size.height * 0.45f),
                        strokeWidth = 4f
                    )
                    drawLine(
                        color = Color(0xFF0D7377),
                        start = Offset(size.width * 0.22f, size.height * 0.45f),
                        end = Offset(size.width * 0.22f, size.height),
                        strokeWidth = 4f
                    )
                    drawLine(
                        color = Color(0xFF0D7377),
                        start = Offset(size.width * 0.78f, size.height * 0.45f),
                        end = Offset(size.width * 0.78f, size.height),
                        strokeWidth = 4f
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = 2
                ) {
                    branches.forEachIndexed { idx, node ->
                        DiagramNodeCard(
                            index = idx + 2,
                            node = node,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                val edgeBySource = diagram.edges.associateBy { it.fromId }
                diagram.nodes.forEachIndexed { idx, node ->
                    DiagramNodeCard(
                        index = idx + 1,
                        node = node,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val outgoing = edgeBySource[node.id]
                    if (idx < diagram.nodes.lastIndex) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Canvas(modifier = Modifier.size(width = 24.dp, height = 22.dp)) {
                                val cx = size.width / 2f
                                drawLine(
                                    color = Color(0xFF0D7377),
                                    start = Offset(cx, 0f),
                                    end = Offset(cx, size.height - 6f),
                                    strokeWidth = 4f
                                )
                                val arrow = Path().apply {
                                    moveTo(cx, size.height)
                                    lineTo(cx - 7f, size.height - 9f)
                                    lineTo(cx + 7f, size.height - 9f)
                                    close()
                                }
                                drawPath(arrow, color = Color(0xFF0D7377))
                            }
                            if (outgoing != null && outgoing.arrowLabel.isNotBlank()) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = outgoing.arrowLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF334155),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagramNodeCard(
    index: Int,
    node: DiagramNodeSpec,
    modifier: Modifier = Modifier
) {
    val palette = rolePaletteFor(node.role)
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = palette.container,
        border = BorderStroke(1.5.dp, palette.accent)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(palette.accent),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$index",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = node.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.onContainer,
                    fontWeight = FontWeight.SemiBold
                )
                if (node.groupOrLayer.isNotBlank() || node.sublabel.isNotBlank()) {
                    Text(
                        text = listOf(node.groupOrLayer, node.sublabel)
                            .filter { it.isNotBlank() }
                            .joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.onContainer.copy(alpha = 0.88f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoomableDiagramDialog(
    diagram: MedicalDiagramSpec,
    showRasterImage: Boolean,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = diagram.title,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close diagram zoom")
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp)
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 3.5f)
                                offsetX += pan.x
                                offsetY += pan.y
                            }
                        }
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier.graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offsetX,
                            translationY = offsetY
                        )
                    ) {
                        if (showRasterImage && !diagram.localImagePath.isNullOrBlank()) {
                            AsyncImage(
                                model = File(diagram.localImagePath),
                                contentDescription = diagram.title,
                                modifier = Modifier.fillMaxWidth(),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            DiagramBlueprintCanvas(diagram = diagram)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ComparisonTableCard(
    table: ComparisonTable,
    modifier: Modifier = Modifier
) {
    if (table.columns.isEmpty() && table.rows.isEmpty()) return
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = table.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
            ) {
                if (table.columns.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                            .padding(vertical = 8.dp, horizontal = 10.dp)
                    ) {
                        table.columns.forEach { col ->
                            Text(
                                text = col,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .width(135.dp)
                                    .padding(end = 8.dp)
                            )
                        }
                    }
                }
                table.rows.forEachIndexed { rowIdx, row ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .background(
                                if (rowIdx % 2 == 1) {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            )
                            .padding(vertical = 8.dp, horizontal = 10.dp)
                    ) {
                        row.forEach { cell ->
                            Text(
                                text = cell,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .width(135.dp)
                                    .padding(end = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FlowchartBlockCard(
    flowchart: FlowchartBlock,
    modifier: Modifier = Modifier
) {
    if (flowchart.steps.isEmpty()) return
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = flowchart.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            flowchart.steps.forEachIndexed { idx, step ->
                val palette = rolePaletteFor(step.role)
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = palette.container,
                    border = BorderStroke(1.dp, palette.accent)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${idx + 1}. ${step.label}",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.onContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (step.detail.isNotBlank()) {
                            Text(
                                text = step.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.onContainer
                            )
                        }
                    }
                }
                if (idx < flowchart.steps.lastIndex) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowDownward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
