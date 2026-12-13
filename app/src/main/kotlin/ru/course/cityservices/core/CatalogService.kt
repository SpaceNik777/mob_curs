package ru.course.cityservices.core

import kotlinx.coroutines.CancellationException
import ru.course.cityservices.analytic.AnalyticsTracker
import ru.course.cityservices.domain.ServiceInfo
import ru.course.cityservices.network.CityApi

/**
 * Загрузка каталога: сервис возвращает данные или null, но не пишет
 * в состояние экранов напрямую (ADR-001).
 */
class CatalogService(
    private val api: CityApi,
    private val analytics: AnalyticsTracker,
) {

    suspend fun load(): List<ServiceInfo>? = try {
        val loaded = api.getServices()
        analytics.track(event = "catalog_loaded", params = mapOf("count" to loaded.size.toString()))

        loaded.map { service -> service.toServiceInfo() }
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: Exception) {
        analytics.track(event = "catalog_failed", params = mapOf("type" to exception.javaClass.simpleName))

        null
    }
}
