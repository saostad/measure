package com.measure.arruler

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.measure.arruler.ar.ArMeasurementController
import com.measure.arruler.data.ArchiveRepository
import com.measure.arruler.ui.screens.ArCameraScreen
import com.measure.arruler.ui.screens.ArchiveScreen
import com.measure.arruler.ui.screens.MenuScreen
import com.measure.arruler.ui.screens.ProjectDetailScreen
import com.measure.arruler.ui.theme.MeasureTheme
import kotlinx.coroutines.delay

private enum class AppRoute {
    AR_CAMERA,
    ARCHIVE,
    PROJECT_DETAIL,
    MENU
}

class MainActivity : ComponentActivity() {

    private lateinit var arController: ArMeasurementController
    private lateinit var repository: ArchiveRepository

    private var hasCameraPermissionState = mutableStateOf(false)
    private var currentRouteState = mutableStateOf(AppRoute.AR_CAMERA)

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermissionState.value = granted
        if (granted && currentRouteState.value == AppRoute.AR_CAMERA) {
            arController.onResume(hasCameraPermission = true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        repository = ArchiveRepository(applicationContext)
        arController = ArMeasurementController(this)
        arController.applySettings(repository.settings.value)

        hasCameraPermissionState.value = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasCameraPermissionState.value) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }

        setContent {
            MeasureTheme {
                val hudState by arController.hudState.collectAsState()
                val database by repository.database.collectAsState()
                val settings by repository.settings.collectAsState()
                val hasCameraPermission by hasCameraPermissionState
                var route by currentRouteState

                var selectedFolderId by remember { mutableStateOf<String?>(null) }
                var selectedProjectId by remember { mutableStateOf<String?>(null) }
                var saveToast by remember { mutableStateOf<String?>(null) }

                LaunchedEffect(settings) {
                    arController.applySettings(settings)
                }

                LaunchedEffect(saveToast) {
                    if (saveToast != null) {
                        delay(2000)
                        saveToast = null
                    }
                }

                LaunchedEffect(route, hasCameraPermission) {
                    if (route == AppRoute.AR_CAMERA) {
                        arController.onResume(hasCameraPermission)
                    } else {
                        arController.onPause()
                    }
                }

                BackHandler(enabled = route != AppRoute.AR_CAMERA) {
                    when (route) {
                        AppRoute.PROJECT_DETAIL -> route = AppRoute.ARCHIVE
                        AppRoute.MENU -> route = AppRoute.ARCHIVE
                        AppRoute.ARCHIVE -> {
                            if (selectedFolderId != null) {
                                selectedFolderId = null
                            } else {
                                route = AppRoute.AR_CAMERA
                            }
                        }
                        AppRoute.AR_CAMERA -> {}
                    }
                }

                when (route) {
                    AppRoute.AR_CAMERA -> {
                        ArCameraScreen(
                            controller = arController,
                            hudState = hudState,
                            settings = settings,
                            hasCameraPermission = hasCameraPermission,
                            onRequestCameraPermission = {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            },
                            onOpenArchive = {
                                route = AppRoute.ARCHIVE
                            },
                            onCycleUnit = {
                                repository.updateSettings { it.copy(unit = it.unit.next()) }
                            },
                            onCaptureAndSave = {
                                val measurements = arController.currentMeasurements()
                                arController.captureAnnotatedSnapshot { bitmap ->
                                    val thumbPath = bitmap?.let { bmp ->
                                        val path = repository.saveCaptureBitmap(bmp)
                                        bmp.recycle()
                                        path
                                    }
                                    val saved = repository.saveProject(
                                        measurements = measurements,
                                        thumbnailPath = thumbPath
                                    )
                                    saveToast = "Saved ${saved.name}"
                                }
                            },
                            saveToastMessage = saveToast
                        )
                    }

                    AppRoute.ARCHIVE -> {
                        ArchiveScreen(
                            database = database,
                            unit = settings.unit,
                            selectedFolderId = selectedFolderId,
                            onSelectFolder = { selectedFolderId = it },
                            onCreateFolder = { name -> repository.createFolder(name) },
                            onDeleteFolder = { id -> repository.deleteFolder(id) },
                            onOpenProject = { project ->
                                selectedProjectId = project.id
                                route = AppRoute.PROJECT_DETAIL
                            },
                            onStartNewMeasurement = {
                                route = AppRoute.AR_CAMERA
                            },
                            onOpenMenu = {
                                route = AppRoute.MENU
                            }
                        )
                    }

                    AppRoute.PROJECT_DETAIL -> {
                        val project = database.projects.find { it.id == selectedProjectId }
                        if (project != null) {
                            ProjectDetailScreen(
                                project = project,
                                folders = database.folders,
                                unit = settings.unit,
                                onBack = { route = AppRoute.ARCHIVE },
                                onRename = { newName -> repository.renameProject(project.id, newName) },
                                onMoveToFolder = { folderId -> repository.moveProjectToFolder(project.id, folderId) },
                                onDelete = { repository.deleteProject(project.id) }
                            )
                        } else {
                            route = AppRoute.ARCHIVE
                        }
                    }

                    AppRoute.MENU -> {
                        MenuScreen(
                            settings = settings,
                            isDepthSupported = hudState.isDepthSupported,
                            isVirtualFallback = hudState.isVirtualFallback,
                            onUpdateSettings = { transform -> repository.updateSettings(transform) },
                            onOpenArchive = { route = AppRoute.ARCHIVE },
                            onStartNewMeasurement = { route = AppRoute.AR_CAMERA }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        hasCameraPermissionState.value = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (currentRouteState.value == AppRoute.AR_CAMERA) {
            arController.onResume(hasCameraPermissionState.value)
        }
    }

    override fun onPause() {
        super.onPause()
        arController.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        arController.onDestroy()
    }
}
