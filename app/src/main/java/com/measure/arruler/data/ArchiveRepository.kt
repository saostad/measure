package com.measure.arruler.data

import android.content.Context
import android.graphics.Bitmap
import com.measure.arruler.model.AppSettings
import com.measure.arruler.model.ArMeasurement
import com.measure.arruler.model.ArchiveDatabase
import com.measure.arruler.model.ProjectFolder
import com.measure.arruler.model.SavedProject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class ArchiveRepository(private val context: Context) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val dbFile: File get() = File(context.filesDir, "archive_db.json")
    private val settingsFile: File get() = File(context.filesDir, "settings.json")
    val capturesDir: File
        get() = File(context.filesDir, "captures").apply { if (!exists()) mkdirs() }

    private val _database = MutableStateFlow(loadDatabase())
    val database: StateFlow<ArchiveDatabase> = _database.asStateFlow()

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun loadDatabase(): ArchiveDatabase {
        return try {
            if (dbFile.exists()) {
                json.decodeFromString<ArchiveDatabase>(dbFile.readText())
            } else {
                ArchiveDatabase()
            }
        } catch (_: Exception) {
            ArchiveDatabase()
        }
    }

    private fun persistDatabase(db: ArchiveDatabase) {
        _database.value = db
        try {
            dbFile.writeText(json.encodeToString(db))
        } catch (_: Exception) {
        }
    }

    private fun loadSettings(): AppSettings {
        return try {
            if (settingsFile.exists()) {
                json.decodeFromString<AppSettings>(settingsFile.readText())
            } else {
                AppSettings()
            }
        } catch (_: Exception) {
            AppSettings()
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        try {
            settingsFile.writeText(json.encodeToString(next))
        } catch (_: Exception) {
        }
    }

    fun saveCaptureBitmap(bitmap: Bitmap): String? {
        return try {
            val file = File(capturesDir, "capture_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            file.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun saveProject(
        measurements: List<ArMeasurement>,
        thumbnailPath: String?,
        customName: String? = null,
        folderId: String? = null
    ): SavedProject {
        val current = _database.value
        val nextNum = current.projects.size + 1
        val project = SavedProject(
            name = customName?.takeIf { it.isNotBlank() } ?: "ARuler project $nextNum",
            folderId = folderId,
            createdAtMillis = System.currentTimeMillis(),
            thumbnailPath = thumbnailPath,
            measurements = measurements
        )
        persistDatabase(current.copy(projects = listOf(project) + current.projects))
        return project
    }

    fun renameProject(projectId: String, newName: String) {
        if (newName.isBlank()) return
        val current = _database.value
        persistDatabase(
            current.copy(
                projects = current.projects.map {
                    if (it.id == projectId) it.copy(name = newName.trim()) else it
                }
            )
        )
    }

    fun moveProjectToFolder(projectId: String, folderId: String?) {
        val current = _database.value
        persistDatabase(
            current.copy(
                projects = current.projects.map {
                    if (it.id == projectId) it.copy(folderId = folderId) else it
                }
            )
        )
    }

    fun deleteProject(projectId: String) {
        val current = _database.value
        val target = current.projects.find { it.id == projectId }
        target?.thumbnailPath?.let { path ->
            try {
                File(path).delete()
            } catch (_: Exception) {
            }
        }
        persistDatabase(current.copy(projects = current.projects.filterNot { it.id == projectId }))
    }

    fun createFolder(name: String): ProjectFolder {
        val current = _database.value
        val folder = ProjectFolder(
            name = name.trim().ifBlank { "Folder ${current.folders.size + 1}" }
        )
        persistDatabase(current.copy(folders = current.folders + folder))
        return folder
    }

    fun deleteFolder(folderId: String) {
        val current = _database.value
        persistDatabase(
            current.copy(
                folders = current.folders.filterNot { it.id == folderId },
                projects = current.projects.map {
                    if (it.folderId == folderId) it.copy(folderId = null) else it
                }
            )
        )
    }
}
