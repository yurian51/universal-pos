package com.example.di

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.CustomerCacheDao
import com.example.data.local.EventDao
import com.example.data.local.LocalProductRepository
import com.example.data.local.OfflineExpenseQueueDao
import com.example.data.local.OfflineSaleQueueDao
import com.example.data.local.OutboxEventDao
import com.example.data.local.ParkedCartDao
import com.example.data.local.ProductCacheDao
import com.example.data.local.ProductDao
import com.example.data.local.ProductRepository
import com.example.data.local.SimulationScenarioDao
import com.example.data.local.ServiceOrderDao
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
    fun provideAppDatabase(
        @ApplicationContext context: Context
    ): AppDatabase {
        return AppDatabase.getInstance(context)
    }

    @Provides
    fun provideProductDao(database: AppDatabase): ProductDao = database.productDao()

    @Provides
    fun provideProductCacheDao(database: AppDatabase): ProductCacheDao = database.productCacheDao()

    @Provides
    fun provideCustomerCacheDao(database: AppDatabase): CustomerCacheDao = database.customerCacheDao()

    @Provides
    fun provideOfflineSaleQueueDao(database: AppDatabase): OfflineSaleQueueDao = database.offlineSaleQueueDao()

    @Provides
    fun provideOfflineExpenseQueueDao(database: AppDatabase): OfflineExpenseQueueDao = database.offlineExpenseQueueDao()

    @Provides
    fun provideParkedCartDao(database: AppDatabase): ParkedCartDao = database.parkedCartDao()

    @Provides
    fun provideOutboxEventDao(database: AppDatabase): OutboxEventDao = database.outboxEventDao()

    @Provides
    fun provideServiceOrderDao(database: AppDatabase): ServiceOrderDao = database.serviceOrderDao()

    @Provides
    fun provideEventDao(database: AppDatabase): EventDao = database.eventDao()

    @Provides
    fun provideSimulationScenarioDao(database: AppDatabase): SimulationScenarioDao = database.simulationScenarioDao()

    @Provides
    @Singleton
    fun provideLocalProductRepository(productDao: ProductDao): LocalProductRepository {
        return LocalProductRepository(productDao)
    }

    @Provides
    @Singleton
    fun provideProductRepository(productDao: ProductDao): ProductRepository {
        return ProductRepository(productDao)
    }
}
