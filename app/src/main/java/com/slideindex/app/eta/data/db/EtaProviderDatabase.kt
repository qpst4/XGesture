package com.slideindex.app.eta.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProviderEntity::class,
        ProviderModelEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
internal abstract class EtaProviderDatabase : RoomDatabase() {
    abstract fun providerDao(): ProviderDao

    companion object {
        @Volatile
        private var instance: EtaProviderDatabase? = null

        fun get(context: Context): EtaProviderDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    EtaProviderDatabase::class.java,
                    "eta_provider.db",
                ).build().also { instance = it }
            }
    }
}
