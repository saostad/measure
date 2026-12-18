package com.measure.arruler.ui.screens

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Menu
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.measure.arruler.math.UnitFormatter
import com.measure.arruler.model.ArMeasurement
import com.measure.arruler.model.ArchiveDatabase
import com.measure.arruler.model.LengthUnit
import com.measure.arruler.model.ProjectFolder
import com.measure.arruler.model.SavedProject
import com.measure.arruler.ui.theme.ArchiveBgBottom
import com.measure.arruler.ui.theme.ArchiveBgMid
import com.measure.arruler.ui.theme.ArchiveBgTop
import com.measure.arruler.ui.theme.GlassCardBg
import com.measure.arruler.ui.theme.GlassCardBorder
import com.measure.arruler.ui.theme.MutedLavender
import com.measure.arruler.ui.theme.RulerDarkText
import com.measure.arruler.ui.theme.RulerDeepIndigo
import com.measure.arruler.ui.theme.RulerYellow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ArchiveScreen(
    database: ArchiveDatabase,
    unit: LengthUnit,
    selectedFolderId: String?,
    onSelectFolder: (String?) -> Unit,
    onCreateFolder: (String) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onOpenProject: (SavedProject) -> Unit,
    onStartNewMeasurement: () -> Unit,
    onOpenMenu: () -> Unit
) {
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }

    val activeFolder = remember(database.folders, selectedFolderId) {
        database.folders.find { it.id == selectedFolderId }
    }

    val visibleProjects = remember(database.projects, selectedFolderId) {
        if (selectedFolderId == null) {
            database.projects.filter { it.folderId == null }
        } else {
            database.projects.filter { it.folderId == selectedFolderId }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(ArchiveBgTop, ArchiveBgMid, ArchiveBgBottom)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top bar matching 16241.png
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                if (activeFolder == null) {
                    Surface(
                        shape = CircleShape,
                        color = RulerDeepIndigo.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, GlassCardBorder),
                        modifier = Modifier
                            .size(42.dp)
                            .align(Alignment.CenterStart)
                    ) {
                        IconButton(onClick = { showCreateFolderDialog = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "New Folder",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = CircleShape,
                        color = RulerDeepIndigo.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, GlassCardBorder),
                        modifier = Modifier
                            .size(42.dp)
                            .align(Alignment.CenterStart)
                    ) {
                        IconButton(onClick = { onSelectFolder(null) }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to Archive",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                Text(
                    text = activeFolder?.name ?: "Archive",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )

                if (activeFolder != null) {
                    IconButton(
                        onClick = {
                            onDeleteFolder(activeFolder.id)
                            onSelectFolder(null)
                        },
                        modifier = Modifier.align(Alignment.CenterEnd)
                    ) {
                        Icon(
                            imageVector = AppIcons.Trash,
                            contentDescription = "Delete Folder",
                            tint = MutedLavender
                        )
                    }
                }
            }

            if (visibleProjects.isEmpty() && (selectedFolderId != null || database.folders.isEmpty())) {
                // Friendly empty state
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(GlassCardBg)
                        ) {
                            Icon(
                                imageVector = AppIcons.Ruler,
                                contentDescription = null,
                                tint = RulerYellow,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        Text(
                            text = if (activeFolder != null) "Folder is empty" else "No saved measurements yet",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Tap the yellow + button below to start measuring in AR and save your projects.",
                            color = MutedLavender,
                            fontSize = 14.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = 18.dp,
                        end = 18.dp,
                        top = 6.dp,
                        bottom = 110.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(visibleProjects, key = { it.id }) { project ->
                        ProjectRowCard(
                            project = project,
                            unit = unit,
                            onClick = { onOpenProject(project) }
                        )
                    }

                    if (selectedFolderId == null && database.folders.isNotEmpty()) {
                        items(database.folders, key = { it.id }) { folder ->
                            val folderProjects = database.projects.filter { it.folderId == folder.id }
                            FolderRowCard(
                                folder = folder,
                                projects = folderProjects,
                                unit = unit,
                                onClick = { onSelectFolder(folder.id) }
                            )
                        }
                    }
                }
            }
        }

        // Bottom Navigation Bar with overlapping center yellow '+' FAB (matching 16241.png)
        ArchiveBottomBar(
            activeTab = 0,
            onArchiveClick = { onSelectFolder(null) },
            onNewMeasureClick = onStartNewMeasurement,
            onMenuClick = onOpenMenu,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    if (showCreateFolderDialog) {
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            containerColor = ArchiveBgMid,
            title = { Text("Create Folder", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    placeholder = { Text("e.g. Living Room", color = MutedLavender) },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateFolder(newFolderName)
                        newFolderName = ""
                        showCreateFolderDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RulerYellow,
                        contentColor = RulerDarkText
                    )
                ) {
                    Text("Create", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) {
                    Text("Cancel", color = MutedLavender)
                }
            }
        )
    }
}

@Composable
private fun ProjectRowCard(
    project: SavedProject,
    unit: LengthUnit,
    onClick: () -> Unit
) {
    val thumbBitmap = remember(project.thumbnailPath) {
        project.thumbnailPath?.let { path ->
            if (File(path).exists()) BitmapFactory.decodeFile(path) else null
        }
    }

    val summaryText = remember(project, unit) {
        formatProjectSummary(project, unit)
    }
    val dateText = remember(project.createdAtMillis) {
        SimpleDateFormat("d MMM yy, HH:mm", Locale.US).format(Date(project.createdAtMillis))
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = GlassCardBg,
        border = BorderStroke(1.dp, GlassCardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Thumbnail with yellow measurement count badge (matching 16241.png)
            Box(modifier = Modifier.size(62.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(RulerDeepIndigo)
                ) {
                    if (thumbBitmap != null) {
                        Image(
                            bitmap = thumbBitmap.asImageBitmap(),
                            contentDescription = project.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = AppIcons.Ruler,
                            contentDescription = null,
                            tint = RulerYellow,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(RulerYellow)
                ) {
                    Text(
                        text = "${project.measurements.size}",
                        color = RulerDarkText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.name,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = summaryText,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = dateText,
                    color = MutedLavender.copy(alpha = 0.85f),
                    fontSize = 12.sp
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MutedLavender
            )
        }
    }
}

@Composable
private fun FolderRowCard(
    folder: ProjectFolder,
    projects: List<SavedProject>,
    unit: LengthUnit,
    onClick: () -> Unit
) {
    val totalArea = projects.sumOf { it.totalAreaSqMeters.toDouble() }.toFloat()
    val totalPerimeter = projects.sumOf { it.totalPerimeterMeters.toDouble() }.toFloat()

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = GlassCardBg.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, GlassCardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.12f))
            ) {
                Icon(
                    imageVector = AppIcons.Folder,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(30.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.name,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Total:  S = ${UnitFormatter.formatArea(totalArea, unit)}  P = ${UnitFormatter.formatLength(totalPerimeter, unit)}",
                    color = MutedLavender,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${projects.size} ${if (projects.size == 1) "project" else "projects"}",
                    color = MutedLavender.copy(alpha = 0.8f),
                    fontSize = 12.sp
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MutedLavender
            )
        }
    }
}

@Composable
fun ArchiveBottomBar(
    activeTab: Int,
    onArchiveClick: () -> Unit,
    onNewMeasureClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
    ) {
        Surface(
            color = Color(0xCC3B366B),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .align(Alignment.BottomCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 36.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable(onClick = onArchiveClick)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = "Archive",
                        tint = if (activeTab == 0) Color.White else MutedLavender.copy(alpha = 0.65f),
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = "Archive",
                        color = if (activeTab == 0) Color.White else MutedLavender.copy(alpha = 0.65f),
                        fontSize = 11.sp,
                        fontWeight = if (activeTab == 0) FontWeight.Bold else FontWeight.Normal
                    )
                }

                Spacer(modifier = Modifier.width(72.dp))

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable(onClick = onMenuClick)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = "Menu",
                        tint = if (activeTab == 1) Color.White else MutedLavender.copy(alpha = 0.65f),
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = "Menu",
                        color = if (activeTab == 1) Color.White else MutedLavender.copy(alpha = 0.65f),
                        fontSize = 11.sp,
                        fontWeight = if (activeTab == 1) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        // Overlapping Golden Yellow '+' FAB matching 16241.png
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-24).dp)
                .size(64.dp)
                .shadow(10.dp, CircleShape)
                .clip(CircleShape)
                .background(RulerYellow)
                .clickable(onClick = onNewMeasureClick)
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "New AR Measurement",
                tint = RulerDarkText,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

fun formatProjectSummary(project: SavedProject, unit: LengthUnit): String {
    if (project.measurements.isEmpty()) return "Photo snapshot"
    val area = project.totalAreaSqMeters
    val perim = project.totalPerimeterMeters
    return when {
        area > 0.0001f -> "S = ${UnitFormatter.formatArea(area, unit)}   P = ${UnitFormatter.formatLength(perim, unit)}"
        project.measurements.first() is ArMeasurement.Angle -> {
            val a = project.measurements.first() as ArMeasurement.Angle
            "Angle = ${UnitFormatter.formatAngle(a.angleDegrees)}"
        }
        project.measurements.first() is ArMeasurement.Height -> {
            val h = project.measurements.first() as ArMeasurement.Height
            "H = ${UnitFormatter.formatLength(h.heightMeters, unit)}"
        }
        else -> "L = ${UnitFormatter.formatLength(perim, unit)}"
    }
}
