package com.whiteboard.minimal.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

/**
 * Atomic JSON persistence for the canvas.
 *
 * The state is written to a temp file, flushed to disk and then renamed over
 * the real file. A rename inside the same directory is atomic, so a killed
 * process can never leave a half-written canvas behind. A one-deep backup is
 * kept as a second safety net.
 */
class CanvasRepository(context: Context) {

    private val appContext = context.applicationContext
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val stateFile: File
        get() = File(appContext.filesDir, FILE_NAME)

    private val saveMutex = Mutex()

    suspend fun load(): SavedCanvasState = withContext(Dispatchers.IO) {
        readFile(stateFile) ?: readFile(backupFile) ?: SavedCanvasState()
    }

    suspend fun save(state: SavedCanvasState) = withContext(Dispatchers.IO) {
        saveMutex.withLock {
            writeState(state)
        }
    }

    private fun writeState(state: SavedCanvasState) {
        val dir = appContext.filesDir
        if (!dir.exists()) dir.mkdirs()
        val target = stateFile
        val temp = File(dir, "$FILE_NAME.tmp")
        val backup = backupFile
        val payload = json.encodeToString(SavedCanvasState.serializer(), state)
        try {
            FileOutputStream(temp).use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
                out.flush()
                out.fd.sync()
            }
            if (target.exists()) {
                runCatching {
                    target.copyTo(backup, overwrite = true)
                }
            }
            if (!temp.renameTo(target)) {
                // Extremely rare (different mount / locked file): fall back to a copy.
                target.delete()
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
            }
        } catch (_: Throwable) {
            // Never let a failed save crash drawing. The previous file stays intact.
            runCatching { temp.delete() }
        }
    }

    private fun readFile(file: File): SavedCanvasState? {
        if (!file.exists() || file.length() == 0L) return null
        return runCatching {
            json.decodeFromString(SavedCanvasState.serializer(), file.readText())
        }.getOrNull()
    }

    private val backupFile: File
        get() = File(appContext.filesDir, "$FILE_NAME.bak")

    companion object {
        const val FILE_NAME = "canvas_state.json"
    }
}
