package org.marc.documents.editor.files

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.documentDataStore by preferencesDataStore(name = "documents")

object DocumentStoreKeys {
    val IDs = stringSetPreferencesKey("document_ids")
    fun nameKey(id: String) = stringPreferencesKey("name_$id")
    fun uriKey(id: String) = stringPreferencesKey("uri_$id")
    fun sizeKey(id: String) = longPreferencesKey("size_$id")
    fun favoriteKey(id: String) = booleanPreferencesKey("fav_$id")
    fun recentKey(id: String) = booleanPreferencesKey("recent_$id")
}

/** Persiste et recharge la liste des documents ouverts via DataStore. */
class DocumentStore(private val context: Context) {

    suspend fun saveItems(items: List<ManagedDocumentItem>) {
        context.documentDataStore.edit { prefs ->
            prefs[DocumentStoreKeys.IDs] = items.map { it.id }.toSet()
            items.forEach { item ->
                prefs[DocumentStoreKeys.nameKey(item.id)] = item.name
                prefs[DocumentStoreKeys.uriKey(item.id)] = item.uri?.toString() ?: ""
                prefs[DocumentStoreKeys.sizeKey(item.id)] = item.sizeBytes
                prefs[DocumentStoreKeys.favoriteKey(item.id)] = item.isFavorite
                prefs[DocumentStoreKeys.recentKey(item.id)] = item.isRecent
            }
        }
    }

    fun loadItems(): Flow<List<ManagedDocumentItem>> {
        return context.documentDataStore.data.map { prefs ->
            val ids = prefs[DocumentStoreKeys.IDs] ?: emptySet()
            ids.mapNotNull { id ->
                val name = prefs[DocumentStoreKeys.nameKey(id)] ?: return@mapNotNull null
                val uriStr = prefs[DocumentStoreKeys.uriKey(id)] ?: ""
                ManagedDocumentItem(
                    id = id,
                    name = name,
                    uri = if (uriStr.isNotEmpty()) Uri.parse(uriStr) else null,
                    sizeBytes = prefs[DocumentStoreKeys.sizeKey(id)] ?: 0L,
                    modifiedLabel = "",
                    isFavorite = prefs[DocumentStoreKeys.favoriteKey(id)] ?: false,
                    isRecent = prefs[DocumentStoreKeys.recentKey(id)] ?: false
                )
            }
        }
    }
}
