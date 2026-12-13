package ru.course.cityservices.core

import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import ru.course.cityservices.analytic.AnalyticsTracker
import ru.course.cityservices.domain.RequestSyncMerger
import ru.course.cityservices.network.CityApi
import ru.course.cityservices.storage.AppDatabase
import ru.course.cityservices.storage.toEntity
import ru.course.cityservices.storage.toStored
import kotlin.time.Clock

/**
 * Единственный вход обновления данных с сервера (ADR-006): слияние выполняется
 * в одной блокировке с доставкой очереди, устаревшие версии не применяются,
 * событие уведомления регистрируется в той же транзакции, что и новая строка.
 */
class SyncCoordinator(
    private val api: CityApi,
    private val db: AppDatabase,
    private val analytics: AnalyticsTracker,
    private val syncGate: SyncGate,
) {

    /**
     * Возвращает null при успехе или понятный текст ошибки.
     */
    suspend fun refresh(userId: Long): String? = syncGate.exclusive {
        try {
            val serverRows = api.getRequests(userId).map { request -> request.toServerRow() }
            val localRows = db.requestDao().getForUser(userId).map { entity -> entity.toStored() }
            val outcome = RequestSyncMerger.merge(
                local = localRows,
                server = serverRows,
                ownerId = userId,
                nowEpochMs = Clock.System.now().toEpochMilliseconds(),
            )

            db.withTransaction {
                db.requestDao().upsertAll(rows = outcome.upserts.map { merged -> merged.toEntity() })
                outcome.notifications.forEach { event ->
                    db.notificationDao().insertIfAbsent(notification = event.toEntity())
                }
            }
            analytics.track(event = "requests_synced", params = mapOf("count" to serverRows.size.toString()))

            null
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            analytics.track(event = "requests_sync_failed", params = mapOf("type" to exception.javaClass.simpleName))

            "Не удалось обновить заявки"
        }
    }
}
