package ru.course.cityservices.domain

/**
 * Чистое слияние серверных строк с локальными (ADR-006): без базы, сети и Android -
 * полностью покрывается unit-тестами.
 *
 * Правила:
 *  - строка, неизвестная локально, вставляется; уведомление о «первом получении»
 *    не создаётся: нет локального предыдущего статуса;
 *  - локальная строка сопоставляется по ключу операции (повтор отправки) либо по
 *    серверному номеру; при слиянии ожидающая доставки строка становится доставленной;
 *  - ответ с версией меньше известной локально игнорируется (защита от устаревания);
 *  - уведомление создаётся только при фактической смене статуса и идентифицируется
 *    тройкой (владелец, серверный номер, версия): повторная вставка игнорируется
 *    уникальным индексом базы.
 */
object RequestSyncMerger {

    data class MergeOutcome(
        val upserts: List<MergedRequest>,
        val notifications: List<NotificationEvent>,
    )

    fun merge(
        local: List<StoredRequest>,
        server: List<ServerRow>,
        ownerId: Long,
        nowEpochMs: Long,
    ): MergeOutcome {
        val byOperationKey = local.associateBy { request -> request.operationKey }
        val byServerId = local.mapNotNull { request -> request.serverId?.let { id -> id to request } }.toMap()
        val upserts = mutableListOf<MergedRequest>()
        val notifications = mutableListOf<NotificationEvent>()

        for (row in server.filter { it.userId == ownerId }) {
            val existing = byOperationKey[row.operationKey] ?: byServerId[row.serverId]

            if (existing == null) {
                upserts += MergedRequest(
                    operationKey = row.operationKey,
                    serverId = row.serverId,
                    userId = row.userId,
                    serviceId = row.serviceId,
                    statusCode = row.statusCode,
                    comment = row.comment,
                    address = row.address,
                    createdAtEpochMs = row.createdAtEpochMs,
                    deliveryCode = DeliveryStatus.DELIVERED.code,
                    version = row.version,
                )
                continue
            }

            // Устаревший ответ не должен откатывать новое состояние
            if (row.version < existing.version) continue

            val statusChanged = existing.statusCode != row.statusCode
            upserts += MergedRequest(
                operationKey = existing.operationKey,
                serverId = row.serverId,
                userId = existing.userId,
                serviceId = existing.serviceId,
                statusCode = row.statusCode,
                comment = row.comment,
                address = row.address,
                createdAtEpochMs = existing.createdAtEpochMs,
                deliveryCode = DeliveryStatus.DELIVERED.code,
                version = row.version,
            )

            if (statusChanged) {
                notifications += NotificationEvent(
                    ownerId = ownerId,
                    requestId = row.serverId,
                    requestKey = existing.operationKey,
                    text = "Статус заявки №${row.serverId}: ${statusCodeTitle(existing.statusCode)} → ${statusCodeTitle(row.statusCode)}",
                    oldStatusCode = existing.statusCode,
                    newStatusCode = row.statusCode,
                    version = row.version,
                    createdAtEpochMs = nowEpochMs,
                )
            }
        }

        return MergeOutcome(upserts = upserts, notifications = notifications)
    }
}
