package ru.course.cityservices.network

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.UUID

/**
 * Проверки серверного контракта: идемпотентность по ключу операции (ADR-002)
 * и версии строк (ADR-006). Тесты изолированы: у каждого свой экземпляр FakeApi
 * без реальных задержек, поэтому порядок выполнения не влияет на результат.
 */
class FakeApiTest {

    @Test
    fun `заявка создаётся с кодом CREATED и версией один`() = runBlocking {
        val api = FakeApi(simulateDelays = false)

        val created = api.createRequest(
            userId = 1L,
            serviceId = 1L,
            comment = "Первая заявка теста",
            address = "ул. Ленина, 12",
            operationId = UUID.randomUUID().toString(),
        )

        assertEquals("CREATED", created.statusCode)
        assertEquals(1L, created.version)
        assertTrue(created.serverId >= 100_001L)
    }

    @Test
    fun `повтор с тем же ключом операции возвращает прежний результат`() = runBlocking {
        val api = FakeApi(simulateDelays = false)
        val operationId = UUID.randomUUID().toString()

        val first = api.createRequest(userId = 1L, serviceId = 2L, comment = "Одна операция", address = "ул. Ленина, 12", operationId = operationId)
        val second = api.createRequest(userId = 1L, serviceId = 2L, comment = "Одна операция", address = "ул. Ленина, 12", operationId = operationId)

        assertEquals(first.serverId, second.serverId)
        assertEquals(first.version, second.version)

        val history = api.getRequests(userId = 1L)
        assertEquals(1, history.count { request -> request.operationId == operationId })
    }

    @Test
    fun `тайм-аут после фиксации не создаёт вторую заявку при повторе`() = runBlocking {
        val api = FakeApi(simulateDelays = false)
        val operationId = UUID.randomUUID().toString()

        // Создаём четыре неудачных для счётчика вызова через безопасные запросы каталога
        // нельзя: getServices падает на 7-м, поэтому просто выполняем createRequest
        // столько раз, сколько нужно, чтобы пятый общий вызов попал в тайм-аут
        var committed: NetworkRequest? = null
        repeat(times = 4) { attempt ->
            try {
                api.createRequest(
                    userId = 1L,
                    serviceId = 1L,
                    comment = "Прогрев счётчика $attempt",
                    address = "ул. Ленина, 12",
                    operationId = UUID.randomUUID().toString(),
                )
            } catch (expected: IOException) {
                // пятый вызов счётчика падает с тайм-аутом - это и есть фиксация до потери ответа
            }
        }

        try {
            committed = api.createRequest(
                userId = 1L,
                serviceId = 1L,
                comment = "Пятый вызов: сервер фиксирует заявку, ответ теряется",
                address = "ул. Ленина, 12",
                operationId = operationId,
            )
            throw AssertionError("Ожидался IOException после фиксации заявки")
        } catch (expected: IOException) {
            // заявка уже зафиксирована сервером, ответ потерян
        }

        assertNotNull(api.getRequests(userId = 1L).firstOrNull { request -> request.operationId == operationId })

        // Повторная доставка той же операции возвращает зафиксированную строку
        val retried = api.createRequest(
            userId = 1L,
            serviceId = 1L,
            comment = "Пятый вызов: сервер фиксирует заявку, ответ теряется",
            address = "ул. Ленина, 12",
            operationId = operationId,
        )
        assertEquals(operationId, retried.operationId)

        val history = api.getRequests(userId = 1L)
        assertEquals(1, history.count { request -> request.operationId == operationId })
    }

    @Test
    fun `переход статуса на сервере увеличивает версию строки`() = runBlocking {
        val api = FakeApi(
            simulateDelays = false,
            random = object : kotlin.random.Random() {
                override fun nextBits(bitCount: Int): Int = 0
                override fun nextFloat(): Float = 0.0f
            },
        )
        val created = api.createRequest(userId = 1L, serviceId = 1L, comment = "Живущая заявка", address = "ул. Ленина, 12", operationId = UUID.randomUUID().toString())

        // Чтение истории запускает «жизнь» на сервере; детерминированный
        // генератор всегда продвигает заявку на следующий статус
        val updated = api.getRequests(userId = 1L).first { request -> request.serverId == created.serverId }
        assertEquals("ACCEPTED", updated.statusCode)
        assertEquals(created.version + 1, updated.version)
    }

    @Test
    fun `каталог содержит восемь услуг`() = runBlocking {
        val api = FakeApi(simulateDelays = false)

        assertEquals(8, api.getServices().size)
    }
}
