package ru.course.cityservices.core

import android.content.Context
import androidx.room.Room
import ru.course.cityservices.analytic.AnalyticsTracker
import ru.course.cityservices.network.CityApi
import ru.course.cityservices.network.FakeApi
import ru.course.cityservices.storage.AppDatabase
import ru.course.cityservices.storage.DraftStore
import ru.course.cityservices.storage.SessionStore

/**
 * Составной корень зависимостей (ADR-001, ADR-007): создаёт объекты один раз
 * на процесс приложения и соединяет их, но не выполняет пользовательские сценарии.
 * Экраны не обращаются к ServiceLocator: его больше нет.
 */
class AppDependencies private constructor(
    val api: CityApi,
    val db: AppDatabase,
    val sessions: SessionStore,
    val analytics: AnalyticsTracker,
    val drafts: DraftStore,
    val onDeliveryNeeded: () -> Unit,
) {

    val syncGate = SyncGate()

    val sessionManager = SessionManager(api = api, sessions = sessions, analytics = analytics)

    val catalogService = CatalogService(api = api, analytics = analytics)

    val requestService = RequestService(
        api = api,
        db = db,
        analytics = analytics,
        syncGate = syncGate,
        onDeliveryNeeded = onDeliveryNeeded,
    )

    val syncCoordinator = SyncCoordinator(api = api, db = db, analytics = analytics, syncGate = syncGate)

    companion object {

        /**
         * api и dbName вынесены для изолированных проверок на эмуляторе
         */
        fun create(
            context: Context,
            api: CityApi = FakeApi(),
            dbName: String = "city-services.db",
            deliveryNeededCallback: (() -> Unit)? = null,
        ): AppDependencies {
            val appContext = context.applicationContext
            val database = Room.databaseBuilder(
                context = appContext,
                klass = AppDatabase::class.java,
                name = dbName,
            ).addMigrations(AppDatabase.MIGRATION_1_2).build()

            return AppDependencies(
                api = api,
                db = database,
                sessions = SessionStore(appContext),
                analytics = AnalyticsTracker(),
                drafts = DraftStore(appContext),
                onDeliveryNeeded = deliveryNeededCallback ?: { DeliveryWorker.enqueue(appContext) },
            )
        }
    }
}
