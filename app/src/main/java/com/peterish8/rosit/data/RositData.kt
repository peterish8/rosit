package com.peterish8.rosit.data

import android.content.Context
import androidx.room.Room

object RositData {
    const val DATABASE_NAME = "rosit-library.db"
    @Volatile private var instance: RositDatabase? = null
    fun database(context: Context): RositDatabase = instance ?: synchronized(this) {
        instance ?: run { PreUpgradeCopy.make(context.applicationContext); null } ?: Room.databaseBuilder(context.applicationContext, RositDatabase::class.java, DATABASE_NAME)
            .addMigrations(RositDatabase.MIGRATION_1_2, RositDatabase.MIGRATION_2_3, RositDatabase.MIGRATION_3_4, RositDatabase.MIGRATION_4_5, RositDatabase.MIGRATION_5_6, RositDatabase.MIGRATION_6_7, RositDatabase.MIGRATION_7_8, RositDatabase.MIGRATION_8_9, RositDatabase.MIGRATION_9_10, RositDatabase.MIGRATION_10_11, RositDatabase.MIGRATION_11_12, RositDatabase.MIGRATION_12_13)
            .build().also { instance = it }
    }
    fun repository(context: Context): MemoryRepository = MemoryRepository(context.applicationContext, database(context))
}
