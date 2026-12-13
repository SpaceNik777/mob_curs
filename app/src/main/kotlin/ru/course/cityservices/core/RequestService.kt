package ru.course.cityservices.core

import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.course.cityservices.analytic.AnalyticsTracker
import ru.course.cityservices.domain.DeliveryStatus
import ru.course.cityservices.domain.NotificationEvent
import ru.course.cityservices.domain.RequestStatus
import ru.course.cityservices.domain.RequestSyncMerger
import ru.course.cityservices.domain.RequestValidator
import ru.course.cityservices.domain.StoredRequest
import ru.course.cityservices.domain.UserNotification
import ru.course.cityservices.domain.UserRequest
import ru.course.cityservices.network.CityApi
import ru.course.cityservices.storage.AppDatabase
import ru.course.cityservices.storage.toDomain
import ru.course.cityservices.storage.toEntity
import ru.course.cityservices.storage.toStored
import java.io.IOException
import java.util.UUID
import kotlin.time.Clock

/**
 * Отправка заявок с устойчивым ключом операции, очередь доставки, наблюдаемая
 * история и уведомления (ADR-002, ADR-003, ADR-004, ADR-005).
 */
class RequestService(
    private val api: CityApi,
    private val db: AppDatabase,
    private val analytics: AnalyticsTracker,
    private val syncGate: SyncGate,
    private val onDeliveryNeeded: () -> Unit,
) {

    fun observeHistory(userId: Long): Flow<List<UserRequest>> =
        db.requestDao().observeForUser(userId).map { rows -> rows.map { entity -> entity.toDomain() } }

    fun observeNotifications(userId: Long): Flow<List<UserNotification>> =
        db.notificationDao().observeForOwner(userId).map { rows -> rows.map { entity -> entity.toDomain() } }

    fun observeUnreadCount(userId: Long): Flow<Int> = db.notificationDao().observeUnreadCount(userId)

    suspend fun markNotificationRead(userId: Long, notificationId: Long) {
        db.notificationDao().markRead(notificationId = notificationId, ownerId = userId)
    }

    /**
     * Три явных исхода вместо неопределённой строки: доставлено, сохранено до
     * доставки, отклонено валидацией (включая обязательный адрес).
     */
    suspend fun submit(userId: Long, serviceId: Long, comment: String, address: String): SubmitResult {
        val errors = RequestValidator.validate(comment = comment, address = address)

        if (errors.isNotEmpty()) {
            return SubmitResult.Invalid(errors = errors)
        }

        val operationId = UUID.randomUUID().toString()
        val createdAt = Clock.System.now().toEpochMilliseconds()

        // Одна локальная транзакция: заявка и намерение отправить её (ADR-003)
        val pending = ru.course.cityservices.storage.RequestEntity(
            operationId = operationId,
            serverId = null,
            userId = userId,
            serviceId = serviceId,
            statusCode = RequestStatus.CREATED.code,
            comment = comment,
            address = address,
            createdAtEpochMs = createdAt,
            deliveryStatus = DeliveryStatus.PENDING.code,
            version = 0L,
        )
        db.requestDao().insert(request = pending)

        return try {
            val response = api.createRequest(
                userId = userId,
                serviceId = serviceId,
                comment = comment,
                address = address,
                operationId = operationId,
            )
            val delivered = pending.copy(
                serverId = response.serverId,
                statusCode = response.statusCode,
                deliveryStatus = DeliveryStatus.DELIVERED.code,
                version = response.version,
            )
            db.requestDao().update(request = delivered)
            analytics.track(event = "request_created", params = mapOf("serviceId" to serviceId.toString()))

            SubmitResult.Delivered(request = delivered.toDomain())
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            analytics.track(event = "request_queued", params = mapOf("serviceId" to serviceId.toString()))
            onDeliveryNeeded()

            SubmitResult.Queued(request = pending.toDomain())
        }
    }

    /**
     * Доставка сохранённых заявок тем же ключом операции: сервер возвращает
     * прежний результат, дубль невозможен (ADR-002). Выполняется в общей
     * блокировке с синхронизацией (ADR-006). Возвращает true, если очередь пуста.
     */
    suspend fun deliverPending(userId: Long): Boolean = syncGate.exclusive {
        val pending = db.requestDao().pendingForUser(userId)
        var delivered = true

        for (row in pending) {
            try {
                val response = api.createRequest(
                    userId = userId,
                    serviceId = row.serviceId,
                    comment = row.comment,
                    address = row.address,
                    operationId = row.operationId,
                )
                db.requestDao().update(
                    request = row.copy(
                        serverId = response.serverId,
                        statusCode = response.statusCode,
                        deliveryStatus = DeliveryStatus.DELIVERED.code,
                        version = response.version,
                    )
                )
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                delivered = false
            }
        }

        analytics.track(event = "delivery_attempt", params = mapOf("pending" to pending.size.toString()))
        delivered
    }
}

sealed interface SubmitResult {

    data class Delivered(val request: UserRequest) : SubmitResult

    data class Queued(val request: UserRequest) : SubmitResult

    data class Invalid(val errors: List<String>) : SubmitResult
}
