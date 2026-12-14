package com.cardialer.core.data

import android.content.Context
import androidx.room.Room
import com.cardialer.core.data.db.AppDatabase
import com.cardialer.core.data.db.ContactPrefsDao
import com.cardialer.core.data.db.FavoritesDao
import com.cardialer.telephony.api.CallBackend
import com.cardialer.telephony.api.CallLogSource
import com.cardialer.telephony.api.ContactSource
import com.cardialer.telephony.api.PhoneSync
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "cardialer.db")
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .build()

    @Provides
    fun contactPrefsDao(db: AppDatabase): ContactPrefsDao = db.contactPrefsDao()

    @Provides
    fun favoritesDao(db: AppDatabase): FavoritesDao = db.favoritesDao()
}

@Module
@InstallIn(SingletonComponent::class)
interface DataBindings {
    /** Le sorgenti di contatti sono fornite dai moduli telephony (AOSP, produttori…). */
    @Multibinds
    fun contactSources(): Set<ContactSource>

    @Multibinds
    fun callLogSources(): Set<CallLogSource>

    @Multibinds
    fun callBackends(): Set<CallBackend>

    @Multibinds
    fun phoneSyncs(): Set<PhoneSync>
}
