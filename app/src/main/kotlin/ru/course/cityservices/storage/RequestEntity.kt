package ru.course.cityservices.storage

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Заявка в локальной базе (версия 2).
 *
 * Ключ записи - operationId: устойчивая идентичность операции (ADR-002).
 * Для строк, существующих только на сервере (демо-данные, заявки других устройств),
 * ключом выступает "srv-<serverId>". Серверный номер хранится отдельно и
 * до подтверждения равен null. Состояние доставки - самостоятельное поле (ADR-003).
 */
@Entity(
    tableName = "requests",
    indices = [
        Index(value = ["userId"]),
        Index(value = ["deliveryStatus"]),
        Index(value = ["serverId"], unique = true),
    ],
)
data class RequestEntity(
    @PrimaryKey val operationId: String,
    val serverId: Long?,
    val userId: Long,
    val serviceId: Long,
    val statusCode: String,
    val comment: String,
    val address: String,
    val createdAtEpochMs: Long,
    val deliveryStatus: String,
    val version: Long,
)
