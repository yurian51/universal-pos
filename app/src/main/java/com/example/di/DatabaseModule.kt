package com.example.di

import android.content.Context
import com.example.data.local.CustomerCacheDao
import com.example.data.local.LocalProductRepository
import com.example.data.local.OfflineSaleQueueDao
import com.example.data.local.OutboxEventDao
import com.example.data.local.ParkedCartDao
import com.example.data.local.PosDatabase
import com.example.data.local.ProductCacheDao
import com.example.data.local.ProductDao
import com.example.data.local.SimulationScenarioDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun providePosDatabase(
        @ApplicationContext context: Context
    ): PosDatabase {
        return PosDatabase.getInstance(context)
    }

    @Provides
    fun provideProductDao(database: PosDatabase): ProductDao = database.productDao()

    @Provides
    fun provideProductCacheDao(database: PosDatabase): ProductCacheDao = database.productCacheDao()

    @Provides
    fun provideCustomerCacheDao(database: PosDatabase): CustomerCacheDao = database.customerCacheDao()

    @Provides
    fun provideOfflineSaleQueueDao(database: PosDatabase): OfflineSaleQueueDao = database.offlineSaleQueueDao()

    @Provides
    fun provideParkedCartDao(database: PosDatabase): ParkedCartDao = database.parkedCartDao()

    @Provides
    fun provideOutboxEventDao(database: PosDatabase): OutboxEventDao = database.outboxEventDao()

    @Provides
    fun provideSimulationScenarioDao(database: PosDatabase): SimulationScenarioDao = database.simulationScenarioDao()

    @Provides
    @Singleton
    fun provideLocalProductRepository(productDao: ProductDao): LocalProductRepository {
        return LocalProductRepository(productDao)
    }
}
