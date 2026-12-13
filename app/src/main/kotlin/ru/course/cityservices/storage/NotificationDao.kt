package ru.course.cityservices.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Уведомления хранятся в базе с владельцем и признаком прочтения (ADR-006):
 * смена прочтения видна всем подписчикам, повторное событие игнорируется
 * уникальным индексом.
 */
@Dao
interface NotificationDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(notification: NotificationEntity)

    @Query(
        value = "SELECT * FROM notifications WHERE ownerId = :ownerId ORDER BY createdAtEpochMs DESC, id DESC"
    )
    fun observeForOwner(ownerId: Long): Flow<List<NotificationEntity>>

    @Query(
        value = "SELECT COUNT(*) FROM notifications WHERE ownerId = :ownerId AND isRead = 0"
    )
    fun observeUnreadCount(ownerId: Long): Flow<Int>

    @Query(
        value = "UPDATE notifications SET isRead = 1 WHERE id = :notificationId AND ownerId = :ownerId"
    )
    suspend fun markRead(notificationId: Long, ownerId: Long)
}
