package ru.course.cityservices.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Чистое слияние синхронизации (ADR-006): событие создаётся только на реальную
 * смену статуса, устаревшая версия не применяется, повтор слияния не создаёт
 * дубли. Все проверки без базы и Android.
 */
class RequestSyncMergerTest {

    private fun stored(
        key: String,
        serverId: Long?,
        statusCode: String,
        version: Long,
        delivery: String = "DELIVERED",
        userId: Long = 1L,
    ): StoredRequest = StoredRequest(
        operationKey = key,
        serverId = serverId,
        userId = userId,
        serviceId = 1L,
        statusCode = statusCode,
        comment = "Комментарий",
        address = "ул. Ленина, 12",
        createdAtEpochMs = 1_000L,
        deliveryCode = delivery,
        version = version,
    )

    private fun server(
        serverId: Long,
        key: String,
        statusCode: String,
        version: Long,
        userId: Long = 1L,
    ): ServerRow = ServerRow(
        serverId = serverId,
        operationKey = key,
        userId = userId,
        serviceId = 1L,
        statusCode = statusCode,
        comment = "Комментарий",
        address = "ул. Ленина, 12",
        createdAtEpochMs = 1_000L,
        version = version,
    )

    @Test
    fun `неизвестная локально строка вставляется без уведомления`() {
        val outcome = RequestSyncMerger.merge(
            local = emptyList(),
            server = listOf(server(serverId = 100L, key = "srv-100", statusCode = "ACCEPTED", version = 2)),
            ownerId = 1L,
            nowEpochMs = 5_000L,
        )

        assertEquals(1, outcome.upserts.size)
        assertTrue(outcome.upserts.single().deliveryCode == "DELIVERED")
        assertTrue(outcome.notifications.isEmpty())
    }

    @Test
    fun `смена статуса создаёт одно уведомление и повтор слияния не дублирует его`() {
        val local = listOf(stored("srv-100", serverId = 100L, statusCode = "CREATED", version = 1))
        val updated = listOf(server(serverId = 100L, key = "srv-100", statusCode = "ACCEPTED", version = 2))

        val first = RequestSyncMerger.merge(local, updated, ownerId = 1L, nowEpochMs = 5_000L)
        assertEquals(1, first.notifications.size)
        assertEquals("Статус заявки №100: Создана → Принята", first.notifications.single().text)
        assertEquals(2L, first.notifications.single().version)

        // Повторный прогон с теми же серверными данными: статус уже применён - событий нет
        val applied = first.upserts.single().let { merged ->
            stored(merged.operationKey, merged.serverId, merged.statusCode, merged.version)
        }
        val second = RequestSyncMerger.merge(listOf(applied), updated, ownerId = 1L, nowEpochMs = 6_000L)
        assertTrue(second.notifications.isEmpty())
    }

    @Test
    fun `устаревшая версия не применяется`() {
        val local = listOf(stored("srv-100", serverId = 100L, statusCode = "IN_PROGRESS", version = 3))
        val stale = listOf(server(serverId = 100L, key = "srv-100", statusCode = "CREATED", version = 1))

        val outcome = RequestSyncMerger.merge(local, stale, ownerId = 1L, nowEpochMs = 5_000L)

        assertTrue(outcome.upserts.isEmpty())
        assertTrue(outcome.notifications.isEmpty())
    }

    @Test
    fun `ожидающая доставки заявка сливается по ключу операции`() {
        val pending = stored("op-42", serverId = null, statusCode = "CREATED", version = 0, delivery = "PENDING")
        val serverResponse = listOf(server(serverId = 300L, key = "op-42", statusCode = "CREATED", version = 1))

        val outcome = RequestSyncMerger.merge(listOf(pending), serverResponse, ownerId = 1L, nowEpochMs = 5_000L)

        val merged = outcome.upserts.single()
        assertEquals("op-42", merged.operationKey)
        assertEquals(300L, merged.serverId)
        assertEquals("DELIVERED", merged.deliveryCode)
        assertTrue(outcome.notifications.isEmpty())
    }

    @Test
    fun `чужие заявки не попадают в результат владельца`() {
        val outcome = RequestSyncMerger.merge(
            local = emptyList(),
            server = listOf(server(serverId = 500L, key = "srv-500", statusCode = "CREATED", version = 1, userId = 2L)),
            ownerId = 1L,
            nowEpochMs = 5_000L,
        )

        assertTrue(outcome.upserts.isEmpty())
        assertTrue(outcome.notifications.isEmpty())
    }

    @Test
    fun `неизвестный код статуса отображается исходной строкой`() {
        val outcome = RequestSyncMerger.merge(
            local = listOf(stored("srv-900", serverId = 900L, statusCode = "CREATED", version = 1)),
            server = listOf(server(serverId = 900L, key = "srv-900", statusCode = "FUTURE_STATUS", version = 2)),
            ownerId = 1L,
            nowEpochMs = 5_000L,
        )

        assertEquals("FUTURE_STATUS", outcome.upserts.single().statusCode)
        assertEquals("Статус заявки №900: Создана → FUTURE_STATUS", outcome.notifications.single().text)
        assertNull(RequestStatus.fromCode("FUTURE_STATUS"))
    }
}
