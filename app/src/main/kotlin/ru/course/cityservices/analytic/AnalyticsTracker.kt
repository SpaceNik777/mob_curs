package ru.course.cityservices.analytic

// Аналитика хранится во внутреннем буфере и вызывается из JVM-теста без платформенных зависимостей
class AnalyticsTracker {

    private val buffer = mutableListOf<Pair<String, Long>>()

    fun track(event: String, params: Map<String, String> = emptyMap()) {
        buffer += event to System.currentTimeMillis()
    }

    fun recentEvents(): List<Pair<String, Long>> = buffer.toList()
}
