package com.focuslock.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import com.focuslock.app.data.db.AppDao
import com.focuslock.app.data.db.AppDatabase
import com.focuslock.app.data.db.BlockEventDao
import com.focuslock.app.data.db.SettingsDao
import com.focuslock.app.data.db.UnlockHistoryDao
import com.focuslock.app.data.db.UsageDao
import com.focuslock.app.data.prefs.focusDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME).build()

    @Provides fun provideAppDao(db: AppDatabase): AppDao = db.appDao()
    @Provides fun provideUsageDao(db: AppDatabase): UsageDao = db.usageDao()
    @Provides fun provideSettingsDao(db: AppDatabase): SettingsDao = db.settingsDao()
    @Provides fun provideUnlockHistoryDao(db: AppDatabase): UnlockHistoryDao = db.unlockHistoryDao()
    @Provides fun provideBlockEventDao(db: AppDatabase): BlockEventDao = db.blockEventDao()

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> = context.focusDataStore
}
