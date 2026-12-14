package com.cardialer.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** Dati dell'app legati a un contatto, indicizzati per [com.cardialer.core.model.Contact.key]. */
@Entity(tableName = "contact_prefs")
data class ContactPrefsEntity(
    @PrimaryKey val contactKey: String,
    val preferredNumber: String?,
)

@Dao
interface ContactPrefsDao {
    @Query("SELECT * FROM contact_prefs")
    fun observeAll(): Flow<List<ContactPrefsEntity>>

    @Upsert
    suspend fun upsert(prefs: ContactPrefsEntity)
}

/**
 * Preferito. Oltre alla chiave tiene nome e numero: se il telefono Bluetooth non è collegato
 * (rubrica vuota) il preferito resta visibile e chiamabile.
 */
@Entity(tableName = "favorites", primaryKeys = ["contactKey", "phone"])
data class FavoriteEntity(
    val contactKey: String,
    val displayName: String,
    val number: String,
    val position: Int,
    /** Telefono a cui appartiene il preferito; "" = in comune a tutti. */
    @ColumnInfo(defaultValue = "")
    val phone: String = "",
)

@Dao
interface FavoritesDao {
    @Query("SELECT * FROM favorites ORDER BY position")
    fun observeAll(): Flow<List<FavoriteEntity>>

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM favorites")
    suspend fun nextPosition(): Int

    @Upsert
    suspend fun upsert(favorite: FavoriteEntity)

    @Upsert
    suspend fun upsertAll(favorites: List<FavoriteEntity>)

    @Query("DELETE FROM favorites WHERE contactKey = :key")
    suspend fun delete(key: String)

    @Query("DELETE FROM favorites WHERE contactKey = :key AND phone IN (:phones)")
    suspend fun delete(key: String, phones: List<String>)

    @Query("UPDATE favorites SET position = :position WHERE contactKey = :key")
    suspend fun setPosition(key: String, position: Int)

    @Transaction
    suspend fun reorder(keys: List<String>) = keys.forEachIndexed { i, key -> setPosition(key, i) }
}

@Database(entities = [ContactPrefsEntity::class, FavoriteEntity::class], version = 3)
abstract class AppDatabase : RoomDatabase() {
    abstract fun contactPrefsDao(): ContactPrefsDao
    abstract fun favoritesDao(): FavoritesDao

    companion object {
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `favorites_new` (`contactKey` TEXT NOT NULL, `displayName` TEXT NOT NULL, " +
                        "`number` TEXT NOT NULL, `position` INTEGER NOT NULL, `phone` TEXT NOT NULL DEFAULT '', " +
                        "PRIMARY KEY(`contactKey`, `phone`))",
                )
                db.execSQL(
                    "INSERT INTO `favorites_new` (`contactKey`, `displayName`, `number`, `position`, `phone`) " +
                        "SELECT `contactKey`, `displayName`, `number`, `position`, '' FROM `favorites`",
                )
                db.execSQL("DROP TABLE `favorites`")
                db.execSQL("ALTER TABLE `favorites_new` RENAME TO `favorites`")
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `favorites` (`contactKey` TEXT NOT NULL, `displayName` TEXT NOT NULL, " +
                        "`number` TEXT NOT NULL, `position` INTEGER NOT NULL, PRIMARY KEY(`contactKey`))",
                )
            }
        }
    }
}
