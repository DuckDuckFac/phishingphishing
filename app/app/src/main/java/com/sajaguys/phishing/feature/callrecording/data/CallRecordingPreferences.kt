package com.sajaguys.phishing.feature.callrecording.data

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private val Context.callRecordingDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "call_recording_prefs"
)

private val KEY_TREE_URI = stringPreferencesKey("recording_tree_uri")
private val KEY_RELATIVE_PATH = stringPreferencesKey("recording_relative_path")

data class CallRecordingFolder(
    val treeUri: Uri,
    val relativePath: String?
) {
    fun toDirectory(): File? {
        val relative = relativePath ?: return null
        return try {
            @Suppress("DEPRECATION")
            val base = Environment.getExternalStorageDirectory()
            File(base, relative)
        } catch (e: Exception) {
            Log.e(TAG, "경로 변환 실패", e)
            null
        }
    }

    companion object {
        private const val TAG = "CallRecordingFolder"
    }
}

@Singleton
class CallRecordingPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {

    val folderFlow: Flow<CallRecordingFolder?> = context.callRecordingDataStore.data
        .map { prefs ->
            val uriString = prefs[KEY_TREE_URI] ?: return@map null
            val relative = prefs[KEY_RELATIVE_PATH]
            CallRecordingFolder(
                treeUri = Uri.parse(uriString),
                relativePath = relative
            )
        }

    suspend fun updateRecordingFolder(treeUri: Uri) {
        withContext(Dispatchers.IO) {
            val relativePath = extractRelativePath(treeUri)
            context.callRecordingDataStore.edit { prefs ->
                prefs[KEY_TREE_URI] = treeUri.toString()
                if (relativePath != null) {
                    prefs[KEY_RELATIVE_PATH] = relativePath
                } else {
                    prefs.remove(KEY_RELATIVE_PATH)
                }
            }
        }
    }

    suspend fun clearRecordingFolder() {
        withContext(Dispatchers.IO) {
            context.callRecordingDataStore.edit { prefs ->
                prefs.remove(KEY_TREE_URI)
                prefs.remove(KEY_RELATIVE_PATH)
            }
        }
    }

    suspend fun getRecordingFolder(): CallRecordingFolder? {
        return folderFlow.firstOrNull()
    }

    private fun extractRelativePath(treeUri: Uri): String? {
        return try {
            val documentId = DocumentsContract.getTreeDocumentId(treeUri)
            if (documentId.isNullOrBlank()) return null

            val parts = documentId.split(":", limit = 2)
            if (parts.size == 2) {
                parts[1]
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "상대 경로 추출 실패", e)
            null
        }
    }

    companion object {
        private const val TAG = "CallRecordingPrefs"
    }
}
