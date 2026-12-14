package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ThreadEntity::class, MessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class MolysDatabase : RoomDatabase() {
    abstract fun molysDao(): MolysDao

    companion object {
        @Volatile
        private var instance: MolysDatabase? = null

        fun getInstance(context: Context): MolysDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MolysDatabase::class.java,
                    "molysai.db"
                ).build().also { instance = it }
            }
        }
    }
}
