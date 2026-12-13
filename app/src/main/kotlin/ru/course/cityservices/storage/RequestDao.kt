package ru.course.cityservices.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Все пользовательские запросы ограничены владельцем сессии (ADR-005):
 * метод «показать всё» намеренно отсутствует. История отдаётся наблюдаемым
 * потоком, чтобы открытый экран получал изменения базы (ADR-004).
 */
@Dao
interface RequestDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(request: RequestEntity)

    @Update
    suspend fun update(request: RequestEntity)

    @Upsert
    suspend fun upsertAll(rows: List<RequestEntity>)

    @Query(
        value = "SELECT * FROM requests WHERE userId = :userId ORDER BY createdAtEpochMs DESC"
    )
    fun observeForUser(userId: Long): Flow<List<RequestEntity>>

    @Query(
        value = "SELECT * FROM requests WHERE userId = :userId ORDER BY createdAtEpochMs DESC"
    )
    suspend fun getForUser(userId: Long): List<RequestEntity>

    @Query(
        value = "SELECT * FROM requests WHERE userId = :userId AND deliveryStatus = 'PENDING'"
    )
    suspend fun pendingForUser(userId: Long): List<RequestEntity>
}
