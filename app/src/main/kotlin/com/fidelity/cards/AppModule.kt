package com.fidelity.cards

import android.content.Context
import androidx.room.Room
import com.fidelity.cards.data.local.FidelityCardDao
import com.fidelity.cards.data.local.FidelityDatabase
import com.fidelity.cards.data.local.Migrations
import com.fidelity.cards.data.local.PresetCompanyDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides @Singleton
    fun provideDatabase(@ApplicationContext ctx: Context): FidelityDatabase =
        Room.databaseBuilder(ctx, FidelityDatabase::class.java, "fidelity.db")
            // Never wipe user data silently: every schema change needs a real
            // Migration registered in data/local/Migrations.kt
            .addMigrations(*Migrations.ALL)
            .build()

    @Provides @Singleton
    fun provideCardDao(db: FidelityDatabase): FidelityCardDao = db.fidelityCardDao()

    @Provides @Singleton
    fun provideCompanyDao(db: FidelityDatabase): PresetCompanyDao = db.presetCompanyDao()
}
