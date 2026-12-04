package com.conreo.couchytv.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Restores a settings backup pushed over adb, since Google TV has no file
 * picker for Settings > Launcher > Load:
 * `adb push CouchyBackup.json /sdcard/Android/data/<pkg>/files/setup.json`.
 * Runs before the setup wizard, so a fresh install can skip it.
 */
object SetupImport {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun run(context: Context) {
        val loaded = withContext(Dispatchers.IO) {
            val dir = context.getExternalFilesDir(null) ?: return@withContext null
            val src = File(dir, "setup.json")
            if (!src.exists()) return@withContext null
            runCatching { json.decodeFromString(LauncherConfig.serializer(), src.readText()) }
                .getOrNull().also { src.delete() }
        } ?: return
        ConfigStore(context.applicationContext).update {
            loaded.copy(knownApps = it.knownApps, setupDone = true)
        }
    }
}
