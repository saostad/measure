package com.measure.arruler.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import com.measure.arruler.ui.components.AppIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.measure.arruler.math.UnitFormatter
import com.measure.arruler.model.ArMeasurement
import com.measure.arruler.model.LengthUnit
import com.measure.arruler.model.ProjectFolder
import com.measure.arruler.model.SavedProject
import com.measure.arruler.ui.components.MeasurementToolIcon
import com.measure.arruler.ui.theme.ArchiveBgBottom
import com.measure.arruler.ui.theme.ArchiveBgMid
import com.measure.arruler.ui.theme.ArchiveBgTop
import com.measure.arruler.ui.theme.GlassCardBg
import com.measure.arruler.ui.theme.GlassCardBorder
import com.measure.arruler.ui.theme.MutedLavender
import com.measure.arruler.ui.theme.RulerDarkText
import com.measure.arruler.ui.theme.RulerDeepIndigo
import com.measure.arruler.ui.theme.RulerIndigo
import com.measure.arruler.ui.theme.RulerYellow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProjectDetailScreen(
    project: SavedProject,
    folders: List<ProjectFolder>,
    unit: LengthUnit,
    onBack: () -> Unit,
    onRename: (String) -> Unit,
    onMoveToFolder: (String?) -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameText by remember(project.name) { mutableStateOf(project.name) }
    var showMoveDialog by remember { mutableStateOf(false) }

    val bitmap = remember(project.thumbnailPath) {
        project.thumbnailPath?.let { path ->
            if (File(path).exists()) BitmapFactory.decodeFile(path) else null
        }
    }

    val dateStr = remember(project.createdAtMillis) {
        SimpleDateFormat("d MMM yyyy, HH:mm", Locale.US).format(Date(project.createdAtMillis))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ArchiveBgTop, ArchiveBgMid, ArchiveBgBottom)))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = RulerDeepIndigo,
                modifier = Modifier.size(40.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.name,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = dateStr,
                    color = MutedLavender,
                    fontSize = 12.sp
                )
            }
            IconButton(onClick = { showRenameDialog = true }) {
                Icon(Icons.Rounded.Edit, contentDescription = "Rename", tint = Color.White)
            }
            if (folders.isNotEmpty()) {
                IconButton(onClick = { showMoveDialog = true }) {
                    Icon(AppIcons.MoveFolder, contentDescription = "Move to Folder", tint = Color.White)
                }
            }
            IconButton(onClick = {
                onDelete()
                onBack()
            }) {
                Icon(AppIcons.Trash, contentDescription = "Delete", tint = MutedLavender)
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (bitmap != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, GlassCardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.78f)
                    ) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = project.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Summary Badges Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SummaryChip("Items", "${project.measurements.size}", Modifier.weight(1f))
                    if (project.totalAreaSqMeters > 0.0001f) {
                        SummaryChip("Area", UnitFormatter.formatArea(project.totalAreaSqMeters, unit), Modifier.weight(1f))
                    }
                    if (project.totalVolumeCubicMeters > 0.00001f) {
                        SummaryChip("Volume", UnitFormatter.formatVolume(project.totalVolumeCubicMeters, unit), Modifier.weight(1f))
                    }
                }
            }

            item {
                Text(
                    text = "Recorded Measurements",
                    color = MutedLavender,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            itemsIndexed(project.measurements) { index, measurement ->
                MeasurementDetailRow(index = index + 1, measurement = measurement, unit = unit)
            }
        }

        // Bottom Share CTA
        Button(
            onClick = { shareProject(context, project, unit) },
            colors = ButtonDefaults.buttonColors(
                containerColor = RulerYellow,
                contentColor = RulerDarkText
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp)
                .height(54.dp)
        ) {
            Icon(Icons.Rounded.Share, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Share Measurements & Photo", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = ArchiveBgMid,
            title = { Text("Rename Project", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRename(renameText)
                        showRenameDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RulerYellow, contentColor = RulerDarkText)
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel", color = MutedLavender)
                }
            }
        )
    }

    if (showMoveDialog) {
        AlertDialog(
            onDismissRequest = { showMoveDialog = false },
            containerColor = ArchiveBgMid,
            title = { Text("Move to Folder", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GlassCardBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onMoveToFolder(null)
                                showMoveDialog = false
                            }
                    ) {
                        Text(
                            text = "Root Archive",
                            color = Color.White,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                    folders.forEach { folder ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (project.folderId == folder.id) RulerIndigo else GlassCardBg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onMoveToFolder(folder.id)
                                    showMoveDialog = false
                                }
                        ) {
                            Text(
                                text = folder.name,
                                color = Color.White,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showMoveDialog = false }) {
                    Text("Close", color = MutedLavender)
                }
            }
        )
    }
}

@Composable
private fun SummaryChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = GlassCardBg,
        border = BorderStroke(1.dp, GlassCardBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = label, color = MutedLavender, fontSize = 11.sp)
            Spacer(Modifier.height(2.dp))
            Text(text = value, color = RulerYellow, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun MeasurementDetailRow(index: Int, measurement: ArMeasurement, unit: LengthUnit) {
    val lines = remember(measurement, unit) { describeMeasurement(measurement, unit) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = GlassCardBg,
        border = BorderStroke(1.dp, GlassCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(RulerDeepIndigo)
            ) {
                MeasurementToolIcon(tool = measurement.tool, tint = RulerYellow, size = 22.dp)
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "#$index • ${measurement.tool.label}",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                lines.forEach { line ->
                    Text(
                        text = line,
                        color = MutedLavender,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

fun describeMeasurement(m: ArMeasurement, unit: LengthUnit): List<String> = when (m) {
    is ArMeasurement.Line -> listOf("Length: ${UnitFormatter.formatLength(m.lengthMeters, unit)}")
    is ArMeasurement.Height -> listOf("Height: ${UnitFormatter.formatLength(m.heightMeters, unit)}")
    is ArMeasurement.Distance -> listOf("Distance: ${UnitFormatter.formatDistanceShort(m.distanceMeters, unit)}")
    is ArMeasurement.Angle -> listOf(
        "Angle: ${UnitFormatter.formatAngle(m.angleDegrees)}",
        "Legs: ${UnitFormatter.formatLength(m.legABMeters, unit)} / ${UnitFormatter.formatLength(m.legBCMeters, unit)}"
    )
    is ArMeasurement.Polygon -> listOf(
        "Area (S): ${UnitFormatter.formatArea(m.areaSqMeters, unit)}",
        "Perimeter (P): ${UnitFormatter.formatLength(m.perimeterMeters, unit)} (${m.vertices.size} corners)"
    )
    is ArMeasurement.Cube -> listOf(
        "Dimensions: ${UnitFormatter.formatLength(m.widthMeters, unit)} × ${UnitFormatter.formatLength(m.depthMeters, unit)} × ${UnitFormatter.formatLength(m.heightMeters, unit)}",
        "Base Area (S): ${UnitFormatter.formatArea(m.baseAreaSqMeters, unit)} • Perimeter: ${UnitFormatter.formatLength(m.perimeterMeters, unit)}",
        "Volume (V): ${UnitFormatter.formatVolume(m.volumeCubicMeters, unit)}"
    )
    is ArMeasurement.Cylinder -> listOf(
        "Radius: ${UnitFormatter.formatLength(m.radiusMeters, unit)} • Height: ${UnitFormatter.formatLength(m.heightMeters, unit)}",
        "Base Area (S): ${UnitFormatter.formatArea(m.baseAreaSqMeters, unit)} • Circumference (P): ${UnitFormatter.formatLength(m.perimeterMeters, unit)}",
        "Volume (V): ${UnitFormatter.formatVolume(m.volumeCubicMeters, unit)}"
    )
}

private fun shareProject(context: Context, project: SavedProject, unit: LengthUnit) {
    val report = buildString {
        appendLine(project.name)
        appendLine("Measured with AR Ruler")
        appendLine()
        project.measurements.forEachIndexed { idx, m ->
            appendLine("${idx + 1}. ${m.tool.label}")
            describeMeasurement(m, unit).forEach { appendLine("   $it") }
        }
    }

    val intent = Intent(Intent.ACTION_SEND).apply {
        putExtra(Intent.EXTRA_SUBJECT, project.name)
        putExtra(Intent.EXTRA_TEXT, report)
        val file = project.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
        if (file != null) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } else {
            type = "text/plain"
        }
    }
    context.startActivity(Intent.createChooser(intent, "Share ${project.name}"))
}
