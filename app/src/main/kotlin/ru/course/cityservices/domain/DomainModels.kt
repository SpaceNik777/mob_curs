package ru.course.cityservices.domain

import kotlin.time.Instant

/**
 * Устойчивый код статуса и его отображаемая надпись. Код хранится и передаётся,
 * надпись вычисляется для показа: переименование статуса не меняет контракт (ADR-008).
 */
enum class RequestStatus(val code: String, val title: String) {
    CREATED(code = "CREATED", title = "Создана"),

    ACCEPTED(code = "ACCEPTED", title = "Принята"),

    IN_PROGRESS(code = "IN_PROGRESS", title = "В работе"),

    DONE(code = "DONE", title = "Выполнена"),
    ;

    /**
     * Единственный допустимый следующий статус; для DONE - null
     */
    fun next(): RequestStatus? = when (this) {
        CREATED -> ACCEPTED
        ACCEPTED -> IN_PROGRESS
        IN_PROGRESS -> DONE
        DONE -> null
    }

    companion object {

        /**
         * Неизвестный код возвращается как null: отображение показывает исходную строку,
         * но не подменяет её знакомым статусом
         */
        fun fromCode(code: String): RequestStatus? =
            entries.firstOrNull { entry -> entry.code == code }
    }
}

/**
 * Отображаемая надпись статуса; неизвестный код показывается как есть
 */
fun statusCodeTitle(code: String): String = RequestStatus.fromCode(code)?.title ?: code

/**
 * Состояние доставки на сервер - отдельное измерение, не путается со статусом исполнения
 */
enum class DeliveryStatus(val code: String, val title: String) {
    PENDING(code = "PENDING", title = "Ожидает отправки"),

    DELIVERED(code = "DELIVERED", title = "Доставлено"),
    ;

    companion object {

        fun fromCode(code: String): DeliveryStatus =
            entries.firstOrNull { entry -> entry.code == code } ?: PENDING
    }
}

/**
 * Услуга каталога в терминах приложения
 */
data class ServiceInfo(
    val id: Long,
    val title: String,
    val description: String,
    val category: String,
)

/**
 * Заявка, понятная экранам: идентичность операции и серверный номер хранятся отдельно.
 */
data class UserRequest(
    val operationKey: String,
    val serverId: Long?,
    val userId: Long,
    val serviceId: Long,
    val statusCode: String,
    val delivery: DeliveryStatus,
    val comment: String,
    val address: String,
    val createdAt: Instant,
) {

    /**
     * Отображаемый номер: до подтверждения сервером номер не присвоен
     */
    val displayNumber: String get() = serverId?.toString() ?: "—"
}

/**
 * Уведомление об изменении статуса заявки пользователя
 */
data class UserNotification(
    val id: Long,
    val requestId: Long,
    val text: String,
    val createdAt: Instant,
    val isRead: Boolean,
)

/**
 * Пользователь сессии: идентификатор фиксируется при начале операции (ADR-005)
 */
data class SessionInfo(
    val userId: Long,
    val username: String,
    val displayName: String,
)

/**
 * Локально сохранённая строка заявки в терминах домена - без Room-аннотаций (ADR-008)
 */
data class StoredRequest(
    val operationKey: String,
    val serverId: Long?,
    val userId: Long,
    val serviceId: Long,
    val statusCode: String,
    val comment: String,
    val address: String,
    val createdAtEpochMs: Long,
    val deliveryCode: String,
    val version: Long,
)

/**
 * Строка сервера в терминах домена - без сетевых DTO (ADR-008)
 */
data class ServerRow(
    val serverId: Long,
    val operationKey: String,
    val userId: Long,
    val serviceId: Long,
    val statusCode: String,
    val comment: String,
    val address: String,
    val createdAtEpochMs: Long,
    val version: Long,
)

/**
 * Результат слияния: строки для записи и события уведомлений
 */
data class MergedRequest(
    val operationKey: String,
    val serverId: Long?,
    val userId: Long,
    val serviceId: Long,
    val statusCode: String,
    val comment: String,
    val address: String,
    val createdAtEpochMs: Long,
    val deliveryCode: String,
    val version: Long,
)

data class NotificationEvent(
    val ownerId: Long,
    val requestId: Long,
    val requestKey: String,
    val text: String,
    val oldStatusCode: String,
    val newStatusCode: String,
    val version: Long,
    val createdAtEpochMs: Long,
)

/**
 * Правила жизни заявки: какие переходы статусов разрешены
 */
object StatusRules {

    fun allowedTransitions(from: RequestStatus): List<RequestStatus> =
        listOfNotNull(element = from.next())

    fun isTerminal(status: RequestStatus): Boolean = status == RequestStatus.DONE
}
