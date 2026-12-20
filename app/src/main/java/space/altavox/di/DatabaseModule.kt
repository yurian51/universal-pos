package space.altavox.di

import android.content.Context
import space.altavox.data.automation.RoomPaymentCallbackIdempotencyStore
import space.altavox.data.local.AppDatabase
import space.altavox.domain.finance.PaymentGatewayRegistry
import space.altavox.data.local.CatalogImageJobDao
import space.altavox.data.local.CustomerCacheDao
import space.altavox.data.local.DebtFollowUpDao
import space.altavox.data.local.DebtReminderDao
import space.altavox.data.local.EventDao
import space.altavox.data.local.LocalProductRepository
import space.altavox.data.local.OfflineDebtPaymentQueueDao
import space.altavox.data.local.OfflineExpenseQueueDao
import space.altavox.data.local.OfflineSaleQueueDao
import space.altavox.data.local.OutboxEventDao
import space.altavox.data.local.PaperDao
import space.altavox.data.local.ParkedCartDao
import space.altavox.data.local.ProcessedPaymentCallbackDao
import space.altavox.data.local.ProductCacheDao
import space.altavox.data.local.ProductDao
import space.altavox.data.local.ProductRepository
import space.altavox.data.local.PromiseToPayDao
import space.altavox.data.local.SimulationScenarioDao
import space.altavox.data.local.ServiceOrderDao
import space.altavox.data.local.StockTransferCacheDao
import space.altavox.data.local.AutomationDao
import space.altavox.data.local.SecurityEventDao
import space.altavox.data.local.SmsDao
import space.altavox.data.local.OmniaDao
import space.altavox.data.local.FimiPayDao
import space.altavox.data.local.UniversalTrustDao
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
        return AppDatabase.getInstance(context).also { db ->
            PaymentGatewayRegistry.bindPersistentStore(
                RoomPaymentCallbackIdempotencyStore(db.processedPaymentCallbackDao())
            )
        }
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
    fun provideProcessedPaymentCallbackDao(database: AppDatabase): ProcessedPaymentCallbackDao =
        database.processedPaymentCallbackDao()

    @Provides
    fun provideCatalogImageJobDao(database: AppDatabase): CatalogImageJobDao =
        database.catalogImageJobDao()

    @Provides
    fun provideStockTransferCacheDao(database: AppDatabase): StockTransferCacheDao =
        database.stockTransferCacheDao()

    @Provides
    fun provideDebtReminderDao(database: AppDatabase): DebtReminderDao = database.debtReminderDao()

    @Provides
    fun providePromiseToPayDao(database: AppDatabase): PromiseToPayDao = database.promiseToPayDao()

    @Provides
    fun provideDebtFollowUpDao(database: AppDatabase): DebtFollowUpDao = database.debtFollowUpDao()

    @Provides
    fun provideOfflineDebtPaymentQueueDao(database: AppDatabase): OfflineDebtPaymentQueueDao =
        database.offlineDebtPaymentQueueDao()

    @Provides
    fun providePaperDao(database: AppDatabase): PaperDao = database.paperDao()

    @Provides
    fun provideUniversalTrustDao(database: AppDatabase): UniversalTrustDao = database.universalTrustDao()

    @Provides
    fun provideSecurityEventDao(database: AppDatabase): SecurityEventDao = database.securityEventDao()

    @Provides
    fun provideAutomationDao(database: AppDatabase): AutomationDao = database.automationDao()

    @Provides
    fun provideSmsDao(database: AppDatabase): SmsDao = database.smsDao()

    @Provides
    fun provideOmniaDao(database: AppDatabase): OmniaDao = database.omniaDao()

    @Provides
    fun provideFimiPayDao(database: AppDatabase): FimiPayDao = database.fimiPayDao()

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
