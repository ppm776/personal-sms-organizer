package com.personalsmsorganizer.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        MessageEntity::class,
        MessageFtsEntity::class,
        SenderRuleEntity::class,
        DeletedKeyEntity::class,
        MoneyEntity::class,
        MoneyUserEntity::class,
        EventEntity::class,
        EventUserEntity::class,
        MmsPendingEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class OrganizerDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao

    companion object {
        @Volatile
        private var instance: OrganizerDatabase? = null

        fun create(context: Context): OrganizerDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    OrganizerDatabase::class.java,
                    "personal-sms-organizer.db"
                ).build().also { instance = it }
            }
    }
}
