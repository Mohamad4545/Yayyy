package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [VirtualMachine::class, VirtualFile::class], version = 1, exportSchema = false)
abstract class VMDatabase : RoomDatabase() {
    abstract fun vmDao(): VMDao

    companion object {
        @Volatile
        private var INSTANCE: VMDatabase? = null

        fun getDatabase(context: Context): VMDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    VMDatabase::class.java,
                    "hypervisor_vm_db"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
