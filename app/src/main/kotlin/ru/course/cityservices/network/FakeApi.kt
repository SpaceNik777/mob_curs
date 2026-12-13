package ru.course.cityservices.network

import kotlinx.coroutines.delay
import java.io.File
import java.io.IOException
import kotlin.random.Random
import kotlin.time.Clock

/**
 * Фейковый «сервер». Симулирует задержки, периодические сбои и «жизнь» заявок.
 *
 * Контракт по ADR-002/006:
 *  - createRequest идемпотентен по operationId: повтор возвращает уже созданную заявку;
 *  - тайм-аут имитируется ПОСЛЕ фиксации заявки на сервере (ответ теряется, а не заявка);
 *  - каждая строка несёт версию, увеличивающуюся при изменении статуса;
 *  - статусы передаются устойчивыми кодами.
 *
 * Как настоящий сервер, состояние переживает перезапуск клиентского приложения:
 * при передаче persistenceFile строки и счётчик идентификаторов хранятся в файле,
 * поэтому идентификаторы не переиспользуются после перезапуска процесса (устранение
 * взаимодействия A01: сброс памяти сервера против постоянной локальной базы).
 *
 * Сбои детерминированы (общий счётчик вызовов, сбрасывается при старте процесса):
 *   - каждый 5-й вызов createRequest: сервер принял заявку, но ответ не дошёл;
 *   - каждый 7-й вызов getServices падает;
 *   - каждый 11-й вызов login возвращает ошибку сервера;
 *   - каждый 13-й вызов getRequests падает.
 */
class FakeApi(
    private val simulateDelays: Boolean = true,
    private val random: Random = Random.Default,
    persistenceFile: File? = null,
) : CityApi {

    private data class DemoUser(val id: Long, val displayName: String, val password: String)

    private val users = mapOf(
        "RUT" to DemoUser(id = 1L, displayName = "RUT MIIT", password = "RUT"),
    )

    private val services = listOf(
        NetworkService(id = 1L, title = "Уборка снега", description = "Сообщить о необходимости расчистки снега.", category = "Дороги"),
        NetworkService(id = 2L, title = "Освещение", description = "Сообщить о неисправном уличном фонаре.", category = "Дворы"),
        NetworkService(id = 3L, title = "Дорожное покрытие", description = "Сообщить о ямах и повреждениях дороги.", category = "Дороги"),
        NetworkService(id = 4L, title = "Вывоз мусора", description = "Сообщить о переполненном контейнере.", category = "Дворы"),
        NetworkService(id = 5L, title = "Водоснабжение", description = "Сообщить об утечке или отключении воды.", category = "Коммуникации"),
        NetworkService(id = 6L, title = "Благоустройство", description = "Предложить улучшение двора или парка.", category = "Дворы"),
        NetworkService(id = 7L, title = "Парковки", description = "Сообщить о нарушении правил парковки или разметки.", category = "Транспорт"),
        NetworkService(id = 8L, title = "Зелёные насаждения", description = "Сообщить о повреждённом дереве или клумбе.", category = "Дворы"),
    )

    private data class ServerRequest(
        val serverId: Long,
        val operationId: String,
        val userId: Long,
        val serviceId: Long,
        var statusCode: String,
        val comment: String,
        val address: String,
        val createdAtEpochMs: Long,
        var version: Long,
    )

    // Состояние сервера. Идентификаторы выдаёт сервер и не переиспользуются:
    // при первом старте база идентификаторов берётся от текущего времени,
    // при последующих — из файла состояния
    private val serverRequests = mutableListOf<ServerRequest>()
    private val byOperationId = mutableMapOf<String, ServerRequest>()
    private var nextServerId = 100_001L
    private var calls = 0

    private data class DemoRow(
        val serviceId: Long,
        val statusCode: String,
        val comment: String,
        val address: String,
        val daysAgo: Long,
        val userId: Long,
    )

    private val demoRequests = listOf(
        DemoRow(serviceId = 1L, statusCode = "IN_PROGRESS", comment = "Пункт у дома 12 не расчищен третий день.", address = "ул. Ленина, 12", daysAgo = 3L, userId = 1L),
        DemoRow(serviceId = 2L, statusCode = "DONE", comment = "Фонарь у подъезда не горит с пятницы.", address = "ул. Ленина, 12", daysAgo = 6L, userId = 1L),
        DemoRow(serviceId = 4L, statusCode = "ACCEPTED", comment = "Контейнер во дворе переполнен.", address = "пр. Мира, 4", daysAgo = 1L, userId = 1L),
        DemoRow(serviceId = 3L, statusCode = "CREATED", comment = "Яма на выезде со двора, примерно 40 см.", address = "ул. Садовая, 3", daysAgo = 5L, userId = 2L),
    )

    private val stateFile: File? = persistenceFile

    init {
        val restored = stateFile?.let { file -> restoreState(file) } == true

        if (!restored) {
            // База идентификаторов от времени: повторный запуск процесса
            // не переиспользует идентификаторы, выданные ранее
            nextServerId = 100_000L + System.currentTimeMillis() / 60_000L
            seedDemoRequests()
            persistState()
        }
    }

    /**
     * Сохранение состояния сервера: строки и счётчик идентификаторов
     */
    private fun persistState() {
        val file = stateFile ?: return

        val properties = java.util.Properties()
        properties.setProperty("nextServerId", nextServerId.toString())

        for (row in serverRequests) {
            properties.setProperty(
                "request.${row.serverId}",
                listOf(
                    row.serverId,
                    row.operationId,
                    row.userId,
                    row.serviceId,
                    row.statusCode,
                    row.comment,
                    row.address,
                    row.createdAtEpochMs,
                    row.version,
                ).joinToString(SEPARATOR),
            )
        }

        file.outputStream().use { stream -> properties.store(stream, "Fake server state") }
    }

    /**
     * Восстановление состояния; возвращает true, если файл состояния прочитан
     */
    private fun restoreState(file: File): Boolean = try {
        val properties = java.util.Properties()
        file.inputStream().use { stream -> properties.load(stream) }

        nextServerId = properties.getProperty("nextServerId")?.toLong() ?: return false

        for (key in properties.stringPropertyNames()) {
            if (!key.startsWith("request.")) continue

            val parts = properties.getProperty(key).split(SEPARATOR)
            if (parts.size != 9) continue

            val row = ServerRequest(
                serverId = parts[0].toLong(),
                operationId = parts[1],
                userId = parts[2].toLong(),
                serviceId = parts[3].toLong(),
                statusCode = parts[4],
                comment = parts[5],
                address = parts[6],
                createdAtEpochMs = parts[7].toLong(),
                version = parts[8].toLong(),
            )
            serverRequests += row
            byOperationId[row.operationId] = row
        }

        serverRequests.isNotEmpty()
    } catch (exception: Exception) {
        false
    }

    private fun seedDemoRequests() {
        val now = Clock.System.now().toEpochMilliseconds()

        demoRequests.forEach { row ->
            store(
                operationId = "srv-demo-$nextServerId",
                userId = row.userId,
                serviceId = row.serviceId,
                statusCode = row.statusCode,
                comment = row.comment,
                address = row.address,
                createdAtEpochMs = now - row.daysAgo * 24 * 60 * 60 * 1000,
            )
        }
    }

    private fun store(
        operationId: String,
        userId: Long,
        serviceId: Long,
        statusCode: String,
        comment: String,
        address: String,
        createdAtEpochMs: Long,
    ): ServerRequest {
        val row = ServerRequest(
            serverId = nextServerId++,
            operationId = operationId,
            userId = userId,
            serviceId = serviceId,
            statusCode = statusCode,
            comment = comment,
            address = address,
            createdAtEpochMs = createdAtEpochMs,
            version = 1L,
        )
        serverRequests += row
        byOperationId[operationId] = row
        persistState()

        return row
    }

    private fun toNetwork(row: ServerRequest): NetworkRequest = NetworkRequest(
        serverId = row.serverId,
        operationId = row.operationId,
        userId = row.userId,
        serviceId = row.serviceId,
        statusCode = row.statusCode,
        comment = row.comment,
        address = row.address,
        createdAtEpochMs = row.createdAtEpochMs,
        version = row.version,
    )

    override suspend fun login(username: String, password: String): NetworkAuth {
        delayIfNeeded(LOGIN_DELAY)
        calls++

        if (calls % 11 == 0) {
            return NetworkAuth(
                success = false,
                userId = -1L,
                displayName = "",
                error = "Сервер авторизации недоступен. Попробуйте позже."
            )
        }

        val user = users[username.trim()]
            ?: return NetworkAuth(success = false, userId = -1L, displayName = "", error = "Неверное имя пользователя или пароль.")

        if (user.password != password) {
            return NetworkAuth(success = false, userId = -1L, displayName = "", error = "Неверное имя пользователя или пароль.")
        }

        return NetworkAuth(success = true, userId = user.id, displayName = user.displayName)
    }

    override suspend fun getServices(): List<NetworkService> {
        delayIfNeeded(CATALOG_DELAY)
        calls++

        if (calls % 7 == 0) {
            throw IOException("Сеть недоступна")
        }

        return services
    }

    override suspend fun getRequests(userId: Long): List<NetworkRequest> {
        delayIfNeeded(REQUESTS_DELAY)
        calls++

        if (calls % 13 == 0) {
            throw IOException("Сеть недоступна")
        }

        advanceStatuses()
        return serverRequests
            .filter { request -> request.userId == userId }
            .map(::toNetwork)
    }

    override suspend fun createRequest(
        userId: Long,
        serviceId: Long,
        comment: String,
        address: String,
        operationId: String,
    ): NetworkRequest {
        delayIfNeeded(CREATE_DELAY)
        calls++

        // Идемпотентность: повтор с тем же ключом операции возвращает прежний результат
        byOperationId[operationId]?.let { existing -> return toNetwork(existing) }

        val createdAt = Clock.System.now().toEpochMilliseconds()

        if (calls % 5 == 0) {
            // Сервер принимает и фиксирует заявку, но ответ не доходит до клиента
            store(
                operationId = operationId,
                userId = userId,
                serviceId = serviceId,
                statusCode = "CREATED",
                comment = comment,
                address = address,
                createdAtEpochMs = createdAt,
            )

            throw IOException("Тайм-аут запроса")
        }

        return toNetwork(
            store(
                operationId = operationId,
                userId = userId,
                serviceId = serviceId,
                statusCode = "CREATED",
                comment = comment,
                address = address,
                createdAtEpochMs = createdAt,
            )
        )
    }

    // Эмуляция жизни на сервере - часть заявок переходит в следующий статус.
    // Каждое изменение увеличивает версию строки (ADR-006).
    private fun advanceStatuses() {
        val order = listOf("CREATED", "ACCEPTED", "IN_PROGRESS", "DONE")

        for (index in serverRequests.indices) {
            val row = serverRequests[index]
            val position = order.indexOf(row.statusCode)

            if (position in 0 until order.lastIndex && random.nextFloat() < 0.35f) {
                row.statusCode = order[position + 1]
                row.version += 1
            }
        }

        persistState()
    }

    /**
     * Тестовый хук: детерминированный перевод всех незавершённых заявок на следующий статус
     */
    fun advanceStatusesForTesting(force: Boolean = false) {
        val order = listOf("CREATED", "ACCEPTED", "IN_PROGRESS", "DONE")

        for (row in serverRequests) {
            val position = order.indexOf(row.statusCode)

            if (position in 0 until order.lastIndex && (force || Random.nextFloat() < 0.35f)) {
                row.statusCode = order[position + 1]
                row.version += 1
            }
        }
    }

    private suspend fun delayIfNeeded(millis: Long) {
        if (simulateDelays) delay(millis)
    }

    companion object {

        const val LOGIN_DELAY = 700L

        const val CATALOG_DELAY = 800L

        const val REQUESTS_DELAY = 600L

        const val CREATE_DELAY = 900L

        private const val SEPARATOR = "\u001F"
    }
}
