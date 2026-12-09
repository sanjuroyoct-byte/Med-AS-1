package com.example.ui.visualstudio

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.visualstudio.SvgDiagramSanitizer
import com.example.domain.visualstudio.VisualDiagramAsset
import com.example.domain.visualstudio.VisualDiagramSource
import com.example.domain.visualstudio.VisualFlowchart
import com.example.ui.components.MedAsSurfaceCard
import com.example.ui.theme.LocalMedAsColors
import java.io.File

@Composable
fun ZoomableVisualDiagramCard(
    diagram: VisualDiagramAsset,
    modifier: Modifier = Modifier,
    adminActions: (@Composable () -> Unit)? = null
) {
    val ext = LocalMedAsColors.current
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.4f
    val hasUploadedImage = diagram.localImagePath.isNotBlank() || diagram.uploadedImageUrl.isNotBlank()
    val svgValidation = remember(diagram.svgContent) {
        if (diagram.svgContent.isNotBlank()) SvgDiagramSanitizer.sanitizeAndValidate(diagram.svgContent)
        else null
    }
    var inlineZoomPercent by remember(diagram.id) { mutableIntStateOf(100) }
    var showFullScreen by remember(diagram.id) { mutableStateOf(false) }

    MedAsSurfaceCard(
        modifier = modifier.testTag("visual_diagram_card_${diagram.id}"),
        containerColor = MaterialTheme.colorScheme.surface,
        borderColor = if (diagram.flaggedForReview && !diagram.isVerified) {
            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.outlineVariant
        }
    ) {
        // Header + Verification Badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = diagram.title.ifBlank { "Educational Diagram" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (diagram.caption.isNotBlank()) {
                    Text(
                        text = diagram.caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            DiagramVerificationChip(
                isVerified = diagram.isVerified,
                source = diagram.source,
                flaggedForReview = diagram.flaggedForReview
            )
        }

        // Explicit Non-Authoritative Warning if AI-Generated & Unverified
        if (!diagram.isVerified || diagram.flaggedForReview) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = diagram.reviewNote.ifBlank {
                            "Flagged for Admin Verification — AI schematic draft. Verify labels against standard MBBS textbooks before exam reproduction."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }

        // Interactive Diagram Canvas (Uploaded Image OR Safe Sandboxed SVG)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small),
            shape = MaterialTheme.shapes.small,
            color = ext.diagramCanvas,
            border = BorderStroke(0.8.dp, ext.diagramBorder)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                when {
                    hasUploadedImage -> {
                        val imageModel: Any = if (diagram.localImagePath.isNotBlank() && File(diagram.localImagePath).exists()) {
                            File(diagram.localImagePath)
                        } else {
                            diagram.uploadedImageUrl
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp)
                                .clickable { showFullScreen = true },
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = imageModel,
                                contentDescription = diagram.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp)
                                    .graphicsLayer(
                                        scaleX = inlineZoomPercent / 100f,
                                        scaleY = inlineZoomPercent / 100f
                                    )
                            )
                        }
                    }

                    svgValidation != null && svgValidation.isValid -> {
                        SafeSvgWebView(
                            sanitizedSvg = svgValidation.sanitizedSvg,
                            isDarkSurface = isDark,
                            zoomPercent = inlineZoomPercent,
                            interactivePinch = false,
                            height = 260.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("svg_webview_${diagram.id}")
                        )
                    }

                    else -> {
                        // Safe graceful fallback when SVG cannot be verified/rendered
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Schematic Preview Flagged for Admin Review",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            Text(
                                text = svgValidation?.issues?.joinToString(" ")?.ifBlank {
                                    "Diagram source could not be verified automatically. Review the structured label key below or upload a verified diagram in Admin Studio."
                                } ?: "No diagram graphic attached yet. Admin can upload a verified schematic.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                HorizontalDivider(color = ext.diagramBorder.copy(alpha = 0.6f))

                // Zoom Controls Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (hasUploadedImage) "Verified Image • ${inlineZoomPercent}%" else "Vector SVG • ${inlineZoomPercent}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { inlineZoomPercent = (inlineZoomPercent - 25).coerceAtLeast(100) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom out", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { inlineZoomPercent = (inlineZoomPercent + 25).coerceAtMost(250) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom in", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { showFullScreen = true },
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("diagram_fullscreen_btn_${diagram.id}")
                        ) {
                            Icon(
                                Icons.Filled.Fullscreen,
                                contentDescription = "Full-screen pinch zoom",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Structured Label Key / Legend
        if (diagram.labels.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Labelled Structures & Key",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                diagram.labels.forEachIndexed { idx, item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = item.marker.ifBlank { "${idx + 1}" },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (item.explanation.isNotBlank()) {
                                Text(
                                    text = item.explanation,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        if (adminActions != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            adminActions()
        }
    }

    if (showFullScreen) {
        FullScreenDiagramDialog(
            title = diagram.title.ifBlank { "Diagram Zoom" },
            caption = diagram.caption,
            sanitizedSvg = if (!hasUploadedImage && svgValidation?.isValid == true) svgValidation.sanitizedSvg else null,
            imageModel = if (hasUploadedImage) {
                if (diagram.localImagePath.isNotBlank() && File(diagram.localImagePath).exists()) {
                    File(diagram.localImagePath)
                } else {
                    diagram.uploadedImageUrl
                }
            } else null,
            isDarkSurface = isDark,
            onDismiss = { showFullScreen = false }
        )
    }
}

@Composable
fun ZoomableSvgFlowchartCard(
    flowchart: VisualFlowchart,
    modifier: Modifier = Modifier
) {
    val ext = LocalMedAsColors.current
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.4f
    val generatedSvg = remember(flowchart) {
        val candidate = flowchart.customSvg.ifBlank { SvgDiagramSanitizer.buildFlowchartSvg(flowchart) }
        SvgDiagramSanitizer.sanitizeAndValidate(candidate)
    }
    var showFullScreen by remember(flowchart.id) { mutableStateOf(false) }

    MedAsSurfaceCard(
        modifier = modifier.testTag("visual_flowchart_card_${flowchart.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = flowchart.title.ifBlank { "Clinical & Mechanism Flowchart" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (flowchart.subtitle.isNotBlank()) {
                    Text(
                        text = flowchart.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (generatedSvg.isValid) {
                IconButton(onClick = { showFullScreen = true }) {
                    Icon(
                        imageVector = Icons.Filled.Fullscreen,
                        contentDescription = "Zoom flowchart full screen",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (generatedSvg.isValid) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small),
                shape = MaterialTheme.shapes.small,
                color = ext.diagramCanvas,
                border = BorderStroke(0.8.dp, ext.diagramBorder)
            ) {
                val dynamicHeight = (130 + (flowchart.steps.size * 78)).coerceIn(220, 440).dp
                SafeSvgWebView(
                    sanitizedSvg = generatedSvg.sanitizedSvg,
                    isDarkSurface = false, // Flowchart SVG uses crisp academic ivory canvas
                    zoomPercent = 100,
                    interactivePinch = false,
                    height = dynamicHeight,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showFullScreen && generatedSvg.isValid) {
        FullScreenDiagramDialog(
            title = flowchart.title,
            caption = flowchart.subtitle,
            sanitizedSvg = generatedSvg.sanitizedSvg,
            imageModel = null,
            isDarkSurface = false,
            onDismiss = { showFullScreen = false }
        )
    }
}

@Composable
private fun DiagramVerificationChip(
    isVerified: Boolean,
    source: VisualDiagramSource,
    flaggedForReview: Boolean
) {
    val ext = LocalMedAsColors.current
    val (bg, fg, label) = when {
        isVerified && source == VisualDiagramSource.ADMIN_UPLOADED ->
            Triple(ext.verifiedContainer, ext.onVerifiedContainer, "Admin Verified")
        isVerified ->
            Triple(ext.verifiedContainer, ext.onVerifiedContainer, "Verified")
        flaggedForReview ->
            Triple(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer, "Needs Review")
        else ->
            Triple(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, "AI Draft")
    }
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = bg,
        contentColor = fg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isVerified) Icons.Filled.Verified else Icons.Filled.Warning,
                contentDescription = null,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SafeSvgWebView(
    sanitizedSvg: String,
    isDarkSurface: Boolean,
    zoomPercent: Int,
    interactivePinch: Boolean,
    height: Dp? = null,
    modifier: Modifier = Modifier
) {
    val htmlDoc = remember(sanitizedSvg, isDarkSurface, zoomPercent) {
        SvgDiagramSanitizer.buildSafeHtmlDocument(
            sanitizedSvg = sanitizedSvg,
            isDarkSurface = isDarkSurface,
            zoomPercent = zoomPercent
        )
    }
    val sizedModifier = if (height != null) modifier.height(height) else modifier

    AndroidView(
        modifier = sizedModifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(AndroidColor.TRANSPARENT)
                settings.apply {
                    javaScriptEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    blockNetworkLoads = true
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    setSupportZoom(interactivePinch)
                    builtInZoomControls = interactivePinch
                    displayZoomControls = false
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true
                }
                isVerticalScrollBarEnabled = interactivePinch
                isHorizontalScrollBarEnabled = interactivePinch
            }
        },
        update = { webView ->
            if (webView.tag != htmlDoc) {
                webView.tag = htmlDoc
                webView.loadDataWithBaseURL(null, htmlDoc, "text/html", "UTF-8", null)
            }
        }
    )
}

@Composable
private fun FullScreenDiagramDialog(
    title: String,
    caption: String,
    sanitizedSvg: String?,
    imageModel: Any?,
    isDarkSurface: Boolean,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Bar
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Pinch with two fingers to zoom & inspect labels",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (imageModel != null) {
                            IconButton(onClick = {
                                scale = 1f
                                offset = Offset.Zero
                            }) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Reset zoom")
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Close zoom view")
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(if (isDarkSurface) Color(0xFF171B22) else Color(0xFFFFFFFE)),
                    contentAlignment = Alignment.Center
                ) {
                    if (sanitizedSvg != null) {
                        SafeSvgWebView(
                            sanitizedSvg = sanitizedSvg,
                            isDarkSurface = isDarkSurface,
                            zoomPercent = 100,
                            interactivePinch = true,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (imageModel != null) {
                        AsyncImage(
                            model = imageModel,
                            contentDescription = title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        scale = (scale * zoom).coerceIn(1f, 5f)
                                        offset = if (scale > 1f) offset + pan else Offset.Zero
                                    }
                                }
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                )
                        )
                    }
                }

                if (caption.isNotBlank()) {
                    Surface(color = MaterialTheme.colorScheme.surface) {
                        Text(
                            text = caption,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}
