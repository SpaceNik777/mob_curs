package ru.course.cityservices.storage

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Уведомление об изменении статуса заявки (ADR-006).
 *
 * Уникальный индекс (ownerId, requestId, version) делает повторную регистрацию
 * одного и того же события невозможной на уровне базы: вставка с тем же ключом
 * игнорируется независимо от количества параллельных обновлений.
 */
@Entity(
    tableName = "notifications",
    indices = [
        Index(value = ["ownerId", "requestId", "version"], unique = true),
        Index(value = ["ownerId", "isRead"]),
    ],
)
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerId: Long,
    val requestId: Long,
    val requestKey: String,
    val text: String,
    val oldStatusCode: String,
    val newStatusCode: String,
    val version: Long,
    val createdAtEpochMs: Long,
    val isRead: Boolean = false,
)
