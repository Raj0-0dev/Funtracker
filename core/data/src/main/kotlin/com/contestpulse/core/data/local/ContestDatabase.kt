package com.contestpulse.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ContestEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class ContestDatabase : RoomDatabase() {
    abstract fun contestDao(): ContestDao

    companion object {
        @Volatile
        private var instance: ContestDatabase? = null

        fun getInstance(context: Context): ContestDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ContestDatabase::class.java,
                    "contest_pulse.db",
                ).build().also { instance = it }
            }
    }
}
