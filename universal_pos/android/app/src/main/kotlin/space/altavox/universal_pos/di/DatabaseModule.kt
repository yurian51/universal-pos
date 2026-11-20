package space.altavox.universal_pos.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import space.altavox.universal_pos.data.local.AppDatabase
import space.altavox.universal_pos.data.local.HybridOutboxDao
import space.altavox.universal_pos.data.local.ProductDao
import space.altavox.universal_pos.data.repository.ProductRepository
import space.altavox.universal_pos.services.BackgroundSyncService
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
    fun provideProductDao(
        database: AppDatabase
    ): ProductDao = database.productDao()

    @Provides
    fun provideHybridOutboxDao(
        database: AppDatabase
    ): HybridOutboxDao = database.hybridOutboxDao()

    @Provides
    @Singleton
    fun provideProductRepository(
        productDao: ProductDao
    ): ProductRepository = ProductRepository(productDao)

    @Provides
    @Singleton
    fun provideBackgroundSyncService(
        @ApplicationContext context: Context
    ): BackgroundSyncService = BackgroundSyncService(context)
}
