package com.example.adoptme.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.adoptme.dao.MascotaVisitadaDao
import com.example.adoptme.entity.MascotaVisitadaEntity

@Database(
    entities = [MascotaVisitadaEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AdoptMeDatabase : RoomDatabase() {

    abstract fun mascotaVisitadaDao(): MascotaVisitadaDao

    companion object {
        val MIGRACION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE mascotas_visitadas ADD COLUMN imageUrl TEXT")
            }
        }

        @Volatile
        private var INSTANCE: AdoptMeDatabase? = null

        fun obtenerInstancia(contexto: Context): AdoptMeDatabase {
            return INSTANCE ?: synchronized(this) {
                val instancia = Room.databaseBuilder(
                    contexto.applicationContext,
                    AdoptMeDatabase::class.java,
                    "adoptme_local.db"
                )
                    .addMigrations(MIGRACION_1_2)
                    .build()
                INSTANCE = instancia
                instancia
            }
        }
    }
}
