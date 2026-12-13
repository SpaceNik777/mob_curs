package ru.course.cityservices.storage

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.draftStore by preferencesDataStore(name = "drafts")

data class RequestDraft(val comment: String, val address: String)

/**
 * Черновик формы заявки на диске, ограниченный парой «пользователь + услуга» (ADR-007):
 * восстанавливается после пересоздания экрана и перезапуска процесса, не виден
 * другому пользователю и не отправляется автоматически при восстановлении.
 */
class DraftStore(private val context: Context) {

    suspend fun save(userId: Long, serviceId: Long, draft: RequestDraft) {
        context.draftStore.edit { prefs ->
            prefs[commentKey(userId, serviceId)] = draft.comment
            prefs[addressKey(userId, serviceId)] = draft.address
        }
    }

    suspend fun load(userId: Long, serviceId: Long): RequestDraft? {
        val prefs = context.draftStore.data.first()
        val comment = prefs[commentKey(userId, serviceId)] ?: return null

        return RequestDraft(comment = comment, address = prefs[addressKey(userId, serviceId)] ?: "")
    }

    suspend fun clear(userId: Long, serviceId: Long) {
        context.draftStore.edit { prefs ->
            prefs.remove(commentKey(userId, serviceId))
            prefs.remove(addressKey(userId, serviceId))
        }
    }

    private companion object {

        fun commentKey(userId: Long, serviceId: Long) = stringPreferencesKey("draft_${userId}_${serviceId}_comment")

        fun addressKey(userId: Long, serviceId: Long) = stringPreferencesKey("draft_${userId}_${serviceId}_address")
    }
}
