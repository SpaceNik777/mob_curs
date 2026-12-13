package ru.course.cityservices.network

/**
 * Сетевые представления (DTO) - только формат сервера, без Room-аннотаций (ADR-008).
 * Статусы передаются устойчивыми кодами, каждая строка несёт версию изменения.
 */
data class NetworkAuth(
    val success: Boolean,
    val userId: Long,
    val displayName: String,
    val error: String? = null,
)

data class NetworkService(
    val id: Long,
    val title: String,
    val description: String,
    val category: String,
)

data class NetworkRequest(
    val serverId: Long,
    val operationId: String,
    val userId: Long,
    val serviceId: Long,
    val statusCode: String,
    val comment: String,
    val address: String,
    val createdAtEpochMs: Long,
    val version: Long,
)

/**
 * Единственная граница сети. createRequest идемпотентен по operationId:
 * повтор с тем же ключом возвращает уже созданную заявку (ADR-002).
 */
interface CityApi {

    suspend fun login(username: String, password: String): NetworkAuth

    suspend fun getServices(): List<NetworkService>

    suspend fun getRequests(userId: Long): List<NetworkRequest>

    suspend fun createRequest(
        userId: Long,
        serviceId: Long,
        comment: String,
        address: String,
        operationId: String,
    ): NetworkRequest
}
