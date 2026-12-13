package ru.course.cityservices.core

import ru.course.cityservices.domain.ServerRow
import ru.course.cityservices.domain.ServiceInfo
import ru.course.cityservices.network.NetworkRequest
import ru.course.cityservices.network.NetworkService

/**
 * Преобразования на границе сети (ADR-008): сетевые DTO не выходят за компонент сети.
 */
fun NetworkService.toServiceInfo(): ServiceInfo = ServiceInfo(
    id = id,
    title = title,
    description = description,
    category = category,
)

fun NetworkRequest.toServerRow(): ServerRow = ServerRow(
    serverId = serverId,
    operationKey = operationId,
    userId = userId,
    serviceId = serviceId,
    statusCode = statusCode,
    comment = comment,
    address = address,
    createdAtEpochMs = createdAtEpochMs,
    version = version,
)
