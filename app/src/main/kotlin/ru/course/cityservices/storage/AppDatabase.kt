package ru.course.cityservices.storage

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Версия 2: единая таблица заявок с ключом операции и состоянием доставки,
 * плюс таблица уведомлений с уникальным ключом события (ADR-006).
 */
@Database(
    entities = [RequestEntity::class, NotificationEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun requestDao(): RequestDao

    abstract fun notificationDao(): NotificationDao

    companion object {

        /**
         * Перенос данных версии 1 без потери: id → serverId, русские названия статусов
         * переводятся в устойчивые коды, строки помечаются как доставленные.
         */
        val MIGRATION_1_2: Migration = object : Migration(startVersion = 1, endVersion = 2) {

            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS requests_new (
                        operationId TEXT NOT NULL,
                        serverId INTEGER,
                        userId INTEGER NOT NULL,
                        serviceId INTEGER NOT NULL,
                        statusCode TEXT NOT NULL,
                        comment TEXT NOT NULL,
                        address TEXT NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL,
                        deliveryStatus TEXT NOT NULL,
                        version INTEGER NOT NULL,
                        PRIMARY KEY(operationId)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO requests_new (
                        operationId, serverId, userId, serviceId, statusCode,
                        comment, address, createdAtEpochMs, deliveryStatus, version
                    )
                    SELECT
                        'srv-' || id, id, userId, serviceId,
                        CASE status
                            WHEN 'Создана' THEN 'CREATED'
                            WHEN 'Принята' THEN 'ACCEPTED'
                            WHEN 'В работе' THEN 'IN_PROGRESS'
                            WHEN 'Выполнена' THEN 'DONE'
                            ELSE status
                        END,
                        comment, address, createdAt, 'DELIVERED', 1
                    FROM requests
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE requests")
                db.execSQL("ALTER TABLE requests_new RENAME TO requests")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_requests_userId ON requests(userId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_requests_deliveryStatus ON requests(deliveryStatus)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_requests_serverId ON requests(serverId)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS notifications (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        ownerId INTEGER NOT NULL,
                        requestId INTEGER NOT NULL,
                        requestKey TEXT NOT NULL,
                        text TEXT NOT NULL,
                        oldStatusCode TEXT NOT NULL,
                        newStatusCode TEXT NOT NULL,
                        version INTEGER NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL,
                        isRead INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_notifications_ownerId_requestId_version " +
                        "ON notifications(ownerId, requestId, version)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_notifications_ownerId_isRead ON notifications(ownerId, isRead)"
                )
            }
        }
    }
}
