package ru.course.cityservices.core

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Общая блокировка синхронизации и доставки (ADR-006): обновление истории и
 * повторная отправка очереди не выполняются параллельно и не обрабатывают
 * одно событие дважды.
 */
class SyncGate {

    private val mutex = Mutex()

    suspend fun <T> exclusive(block: suspend () -> T): T = mutex.withLock { block() }
}
