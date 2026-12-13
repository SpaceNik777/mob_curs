package ru.course.cityservices.storage

import ru.course.cityservices.domain.DeliveryStatus
import ru.course.cityservices.domain.MergedRequest
import ru.course.cityservices.domain.NotificationEvent
import ru.course.cityservices.domain.StoredRequest
import ru.course.cityservices.domain.UserNotification
import ru.course.cityservices.domain.UserRequest
import kotlin.time.Instant

/**
 * Преобразования на границе хранения (ADR-008): между Room-схемой и доменом.
 */
fun RequestEntity.toDomain(): UserRequest = UserRequest(
    operationKey = operationId,
    serverId = serverId,
    userId = userId,
    serviceId = serviceId,
    statusCode = statusCode,
    delivery = DeliveryStatus.fromCode(deliveryStatus),
    comment = comment,
    address = address,
    createdAt = Instant.fromEpochMilliseconds(createdAtEpochMs),
)

fun RequestEntity.toStored(): StoredRequest = StoredRequest(
    operationKey = operationId,
    serverId = serverId,
    userId = userId,
    serviceId = serviceId,
    statusCode = statusCode,
    comment = comment,
    address = address,
    createdAtEpochMs = createdAtEpochMs,
    deliveryCode = deliveryStatus,
    version = version,
)

fun MergedRequest.toEntity(): RequestEntity = RequestEntity(
    operationId = operationKey,
    serverId = serverId,
    userId = userId,
    serviceId = serviceId,
    statusCode = statusCode,
    comment = comment,
    address = address,
    createdAtEpochMs = createdAtEpochMs,
    deliveryStatus = deliveryCode,
    version = version,
)

fun NotificationEntity.toDomain(): UserNotification = UserNotification(
    id = id,
    requestId = requestId,
    text = text,
    createdAt = Instant.fromEpochMilliseconds(createdAtEpochMs),
    isRead = isRead,
)

fun NotificationEvent.toEntity(): NotificationEntity = NotificationEntity(
    ownerId = ownerId,
    requestId = requestId,
    requestKey = requestKey,
    text = text,
    oldStatusCode = oldStatusCode,
    newStatusCode = newStatusCode,
    version = version,
    createdAtEpochMs = createdAtEpochMs,
    isRead = false,
)
