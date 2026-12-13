package ru.course.cityservices.core

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.BackoffPolicy

/**
 * Фоновая доставка сохранённых заявок (ADR-003): WorkManager выполняет очередь
 * при появлении сети, повторяет с нарастающей паузой и переживает перезапуск
 * процесса. Логика доставки находится в RequestService, worker только вызывает её.
 */
class DeliveryWorker(
    context: Context,
    parameters: WorkerParameters,
    private val dependencies: AppDependencies,
) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val userId = dependencies.sessionManager.currentUserId() ?: return Result.success()
        val queueEmpty = dependencies.requestService.deliverPending(userId = userId)

        return if (queueEmpty || runAttemptCount >= MAX_ATTEMPTS) Result.success() else Result.retry()
    }

    companion object {

        private const val UNIQUE_WORK_NAME = "city-services-delivery"

        private const val MAX_ATTEMPTS = 5

        /**
         * Постановка очереди: после сбоя отправки и при старте приложения.
         * Политика KEEP не сбрасывает уже запланированную обработку.
         */
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<DeliveryWorker>()
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, java.time.Duration.ofSeconds(15))
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request,
            )
        }
    }
}

class DeliveryWorkerFactory(
    private val dependencies: AppDependencies,
) : WorkerFactory() {

    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): androidx.work.ListenableWorker? = when (workerClassName) {
        DeliveryWorker::class.java.name -> DeliveryWorker(appContext, workerParameters, dependencies)
        else -> null
    }
}
