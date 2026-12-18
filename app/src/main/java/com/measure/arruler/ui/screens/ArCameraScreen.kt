package com.measure.arruler.ui.screens

import android.opengl.GLSurfaceView
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import com.measure.arruler.ui.components.AppIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.measure.arruler.ar.ArHudState
import com.measure.arruler.ar.ArMeasurementController
import com.measure.arruler.model.AppSettings
import com.measure.arruler.model.BadgeStyle
import com.measure.arruler.model.MeasurementTool
import com.measure.arruler.model.ScreenBadge
import com.measure.arruler.ui.components.MeasurementToolIcon
import com.measure.arruler.ui.theme.GlassSurface
import com.measure.arruler.ui.theme.MutedLavender
import com.measure.arruler.ui.theme.RulerDarkText
import com.measure.arruler.ui.theme.RulerDeepIndigo
import com.measure.arruler.ui.theme.RulerIndigo
import com.measure.arruler.ui.theme.RulerModeButton
import com.measure.arruler.ui.theme.RulerYellow
import com.measure.arruler.ui.theme.RulerYellowSoft
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun ArCameraScreen(
    controller: ArMeasurementController,
    hudState: ArHudState,
    settings: AppSettings,
    hasCameraPermission: Boolean,
    onRequestCameraPermission: () -> Unit,
    onOpenArchive: () -> Unit,
    onCycleUnit: () -> Unit,
    onCaptureAndSave: () -> Unit,
    saveToastMessage: String?
) {
    val view = LocalView.current
    var showToolPicker by remember { mutableStateOf(false) }
    var showShutterFlash by remember { mutableStateOf(false) }
    var addButtonPulse by remember { mutableStateOf(false) }

    LaunchedEffect(showShutterFlash) {
        if (showShutterFlash) {
            delay(160)
            showShutterFlash = false
        }
    }

    LaunchedEffect(addButtonPulse) {
        if (addButtonPulse) {
            delay(120)
            addButtonPulse = false
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1) Live ARCore / OpenGL ES 3.0 Camera Surface
        if (hasCameraPermission) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    GLSurfaceView(ctx).also { glView ->
                        controller.attachSurfaceView(glView)
                    }
                }
            )
        } else {
            CameraPermissionPlaceholder(onRequestCameraPermission)
        }

        // 2) Projected 3D-to-2D Measurement Pill Badges
        if (hasCameraPermission) {
            Box(modifier = Modifier.fillMaxSize()) {
                for (badge in hudState.badges) {
                    ProjectedBadgeItem(badge = badge)
                }
            }
        }

        // 3) Center AR Crosshair Reticle (matching 16234.png)
        if (hasCameraPermission && !showToolPicker) {
            CenterCrosshairReticle(
                isTracking = hudState.isTracking,
                hasHit = hudState.hasSurfaceHit,
                isSnapped = hudState.isSnapped,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // 4) Top Bar Controls (Archive, Active Mode/Status, Undo, Clear, Unit)
        if (!showToolPicker) Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Archive Button
                Surface(
                    shape = CircleShape,
                    color = GlassSurface,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.size(44.dp)
                ) {
                    IconButton(
                        onClick = onOpenArchive,
                        modifier = Modifier.semantics { contentDescription = "Open Archive" }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = "Archive",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Active Tool Pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = GlassSurface,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.clickable { showToolPicker = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MeasurementToolIcon(
                            tool = hudState.activeTool,
                            tint = RulerYellow,
                            size = 18.dp
                        )
                        Text(
                            text = hudState.activeTool.label,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (hudState.measurementCount > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(RulerYellow)
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = "${hudState.measurementCount}",
                                    color = RulerDarkText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Right cluster: Unit toggle + Undo + Clear
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hudState.hasUndoableContent) {
                        Surface(
                            shape = CircleShape,
                            color = GlassSurface,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier.size(40.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (settings.hapticFeedback) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    }
                                    controller.undo()
                                }
                            ) {
                                Icon(
                                    imageVector = AppIcons.Undo,
                                    contentDescription = "Undo",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = GlassSurface,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier.size(40.dp)
                        ) {
                            IconButton(onClick = { controller.clearAll() }) {
                                Icon(
                                    imageVector = AppIcons.Trash,
                                    contentDescription = "Clear All",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Unit quick-switch chip
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = GlassSurface,
                        border = BorderStroke(1.dp, RulerYellow.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .clickable(onClick = onCycleUnit)
                            .semantics { contentDescription = "Switch Unit" }
                    ) {
                        Text(
                            text = settings.unit.symbol,
                            color = RulerYellow,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Guidance / Tracking status banner (+ Reality Scene switcher ONLY in emulator fallback)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val bannerText = hudState.statusMessage ?: hudState.stepHint
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0x991E1B3A),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (hudState.isSnapped) RulerYellow.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.14f)
                    )
                ) {
                    Text(
                        text = if (hudState.isSnapped) "Snapped to point • Tap +" else bannerText,
                        color = if (hudState.isSnapped) RulerYellow else Color.White.copy(alpha = 0.92f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                if (hudState.isVirtualFallback) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = RulerIndigo.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                        modifier = Modifier.clickable { controller.cycleRealityScene() }
                    ) {
                        Text(
                            text = "${hudState.realityScene.title} ▸",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // 5) Save confirmation toast
        AnimatedVisibility(
            visible = saveToastMessage != null,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 112.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = RulerYellow,
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = RulerDarkText,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = saveToastMessage.orEmpty(),
                        color = RulerDarkText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 6) Bottom Controls (Shutter Capture | Big Yellow '+' | Mode Switcher)
        if (!showToolPicker) Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Optional "Close Shape" pill when measuring Polygon Area with >= 3 points
            AnimatedVisibility(
                visible = hudState.canClosePolygon,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 }
            ) {
                Button(
                    onClick = {
                        if (settings.hapticFeedback) {
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                        }
                        controller.closePolygon()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RulerIndigo,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    modifier = Modifier.padding(bottom = 16.dp)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Close Area", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 42.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Capture / Save Photo Button (matching 16236-16240)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(2.5.dp, Color.White, CircleShape)
                        .clickable {
                            if (settings.hapticFeedback) {
                                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            }
                            showShutterFlash = true
                            onCaptureAndSave()
                        }
                        .semantics { contentDescription = "Save Measurement Snapshot" }
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f))
                    )
                }

                // Center: Big Golden Yellow '+' Button with Halo Glow
                val addScale by animateFloatAsState(
                    targetValue = if (addButtonPulse) 0.90f else 1.0f,
                    label = "addScale"
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(86.dp)
                        .scale(addScale)
                        .clip(CircleShape)
                        .background(RulerYellowSoft)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            addButtonPulse = true
                            val placed = controller.addPoint()
                            if (settings.hapticFeedback) {
                                view.performHapticFeedback(
                                    if (placed) HapticFeedbackConstants.KEYBOARD_TAP
                                    else HapticFeedbackConstants.REJECT
                                )
                            }
                        }
                        .semantics { contentDescription = "Add Measurement Point" }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(66.dp)
                            .shadow(10.dp, CircleShape)
                            .clip(CircleShape)
                            .background(RulerYellow)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add Point",
                            tint = RulerDarkText,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                // Right: Mode Selector Button (indigo frosted circle with active tool icon)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(56.dp)
                        .shadow(6.dp, CircleShape)
                        .clip(CircleShape)
                        .background(RulerModeButton)
                        .border(1.5.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        .clickable { showToolPicker = true }
                        .semantics { contentDescription = "Choose Measurement Tool" }
                ) {
                    MeasurementToolIcon(
                        tool = hudState.activeTool,
                        tint = Color.White,
                        size = 28.dp
                    )
                }
            }
        }

        // 7) Shutter flash effect when saving snapshot
        AnimatedVisibility(
            visible = showShutterFlash,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.65f))
            )
        }

        // 8) Tool Picker Overlay (golden yellow tiles matching 16235.png)
        AnimatedVisibility(
            visible = showToolPicker,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            ToolPickerOverlay(
                selectedTool = hudState.activeTool,
                onSelectTool = { tool ->
                    controller.selectTool(tool)
                    showToolPicker = false
                },
                onDismiss = { showToolPicker = false }
            )
        }
    }
}

@Composable
private fun CenterCrosshairReticle(
    isTracking: Boolean,
    hasHit: Boolean,
    isSnapped: Boolean,
    modifier: Modifier = Modifier
) {
    val ringColor = when {
        isSnapped -> RulerYellow
        hasHit -> Color.White
        isTracking -> Color.White.copy(alpha = 0.55f)
        else -> Color.White.copy(alpha = 0.30f)
    }

    Canvas(modifier = modifier.size(54.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        // Outer subtle shadow ring
        drawCircle(
            color = Color.Black.copy(alpha = 0.32f),
            radius = size.minDimension * 0.42f,
            center = center,
            style = Stroke(width = 3.5.dp.toPx())
        )
        // Outer crisp ring
        drawCircle(
            color = ringColor,
            radius = size.minDimension * 0.42f,
            center = center,
            style = Stroke(width = 2.dp.toPx())
        )
        // Golden center target dot
        drawCircle(
            color = if (hasHit || isSnapped) RulerYellow else Color.White.copy(alpha = 0.6f),
            radius = if (isSnapped) 5.dp.toPx() else 3.8.dp.toPx(),
            center = center
        )
    }
}

@Composable
private fun ProjectedBadgeItem(badge: ScreenBadge) {
    val lines = remember(badge) {
        if (badge.stackedLines.isNotEmpty()) {
            badge.stackedLines
        } else if (badge.text.isNotBlank()) {
            listOf(badge.text to badge.style)
        } else {
            emptyList()
        }
    }
    if (lines.isEmpty()) return

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(0, 0) {
                val maxW = constraints.maxWidth
                val maxH = constraints.maxHeight
                val desiredX = (badge.screenX - placeable.width / 2f).roundToInt()
                val desiredY = (badge.screenY - placeable.height / 2f).roundToInt()
                val clampedX = desiredX.coerceIn(12, (maxW - placeable.width - 12).coerceAtLeast(12))
                val clampedY = desiredY.coerceIn(80, (maxH - placeable.height - 120).coerceAtLeast(80))
                placeable.place(clampedX, clampedY)
            }
        }
    ) {
        lines.forEach { (text, style) ->
            val bg = if (style == BadgeStyle.YELLOW_PRIMARY) RulerYellow else RulerIndigo
            val fg = if (style == BadgeStyle.YELLOW_PRIMARY) RulerDarkText else Color.White
            Surface(
                shape = RoundedCornerShape(50),
                color = if (badge.isLivePreview) bg.copy(alpha = 0.92f) else bg,
                shadowElevation = 4.dp
            ) {
                Text(
                    text = text,
                    color = fg,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ToolPickerOverlay(
    selectedTool: MeasurementTool,
    onSelectTool: (MeasurementTool) -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xD91A1734), Color(0xE8241F46))
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Measurement Tools",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier.size(40.dp)
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Choose an AR ruler mode",
                color = MutedLavender,
                fontSize = 14.sp,
                modifier = Modifier.align(Alignment.Start)
            )

            Spacer(modifier = Modifier.height(24.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(MeasurementTool.entries) { tool ->
                    val isSelected = tool == selectedTool
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = RulerYellow,
                        border = if (isSelected) BorderStroke(3.dp, Color.White) else null,
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .height(126.dp)
                            .clickable { onSelectTool(tool) }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .background(RulerDeepIndigo)
                            ) {
                                MeasurementToolIcon(
                                    tool = tool,
                                    tint = Color.White,
                                    size = 32.dp
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = tool.label,
                                color = RulerDarkText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraPermissionPlaceholder(onGrantClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF332D5E), Color(0xFF1A1732)))
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(RulerYellow)
            ) {
                MeasurementToolIcon(
                    tool = MeasurementTool.LINE,
                    tint = RulerDarkText,
                    size = 44.dp
                )
            }
            Text(
                text = "Camera Access Required",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "AR Ruler uses your camera and depth sensor to measure lengths, heights, angles, areas, and volumes in real time.",
                color = MutedLavender,
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onGrantClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = RulerYellow,
                    contentColor = RulerDarkText
                ),
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp)
            ) {
                Text("Allow Camera", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }
}
