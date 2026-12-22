package com.peterish8.rosit.data

import android.content.Context
import androidx.room.Room

object RositData {
    @Volatile private var instance: RositDatabase? = null
    fun database(context: Context): RositDatabase = instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(context.applicationContext, RositDatabase::class.java, "rosit-library.db")
            .addMigrations(RositDatabase.MIGRATION_1_2, RositDatabase.MIGRATION_2_3, RositDatabase.MIGRATION_3_4, RositDatabase.MIGRATION_4_5, RositDatabase.MIGRATION_5_6, RositDatabase.MIGRATION_6_7)
            .build().also { instance = it }
    }
    fun repository(context: Context): MemoryRepository = MemoryRepository(context.applicationContext, database(context))
}
