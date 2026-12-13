package ru.course.cityservices

import android.app.Application
import androidx.work.Configuration
import ru.course.cityservices.core.AppDependencies
import ru.course.cityservices.core.DeliveryWorkerFactory

/**
 * Инфраструктура живёт на уровне процесса, а не Activity (ADR-007):
 * пересоздание экрана не сбрасывает FakeApi и не переоткрывает базу.
 */
class CityServicesApplication : Application(), Configuration.Provider {

    val dependencies: AppDependencies by lazy { AppDependencies.create(context = this) }

    override fun onCreate() {
        super.onCreate()
        // Возобновление очереди доставки после перезапуска процесса (ADR-003)
        ru.course.cityservices.core.DeliveryWorker.enqueue(this)
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(DeliveryWorkerFactory(dependencies = dependencies))
            .build()
}
