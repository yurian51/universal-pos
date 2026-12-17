package space.altavox.di

import android.content.Context
import space.altavox.R
import space.altavox.data.automation.LocalEventBus
import space.altavox.data.automation.N8nApiClient
import space.altavox.data.automation.N8nAutomationRepository
import space.altavox.data.automation.N8nClientManager
import space.altavox.data.automation.OkHttpN8nTransport
import space.altavox.data.automation.RoomPaymentCallbackIdempotencyStore
import space.altavox.data.export.FirestoreDataExportService
import space.altavox.data.local.EventDao
import space.altavox.data.local.OutboxEventDao
import space.altavox.data.local.PosDatabase
import space.altavox.data.local.ProcessedPaymentCallbackDao
import space.altavox.data.remote.EngineRepository
import space.altavox.data.remote.PosRepository
import space.altavox.data.remote.TrustVerificationRepository
import space.altavox.data.remote.TrustDocumentStorageRepository
import space.altavox.domain.finance.PaymentGatewayRegistry
import space.altavox.nativebridge.services.BackgroundSyncService
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideFirebaseAuth(): FirebaseAuth = Firebase.auth

    @Provides
    @Singleton
    fun provideFirebaseFirestore(
        @ApplicationContext context: Context
    ): FirebaseFirestore {
        val databaseId = context.getString(R.string.firestore_database_id)
        return FirebaseFirestore.getInstance(databaseId).apply {
            runCatching {
                firestoreSettings = firestoreSettings {
                    setLocalCacheSettings(
                        persistentCacheSettings {
                            setSizeBytes(100L * 1024L * 1024L)
                        }
                    )
                }
            }
        }
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpN8nTransport.defaultOkHttpClient()

    @Provides
    @Singleton
    fun provideN8nClientManager(
        okHttpClient: OkHttpClient
    ): N8nClientManager = N8nClientManager(okHttpClient)

    @Provides
    @Singleton
    fun provideLocalEventBus(
        eventDao: EventDao,
        backgroundSyncService: BackgroundSyncService,
        clientManager: N8nClientManager
    ): LocalEventBus = LocalEventBus(
        eventDao = eventDao,
        backgroundSyncService = backgroundSyncService,
        clientManager = clientManager
    )

    @Provides
    @Singleton
    fun providePosRepository(
        @ApplicationContext context: Context,
        db: FirebaseFirestore,
        localDb: PosDatabase,
        auth: FirebaseAuth,
        localEventBus: LocalEventBus
    ): PosRepository = PosRepository(
        db = db,
        localDb = localDb,
        auth = auth,
        appContext = context.applicationContext,
        localEventBus = localEventBus
    )

    @Provides
    @Singleton
    fun provideEngineRepository(
        posRepository: PosRepository
    ): EngineRepository = posRepository.engineRepo

    @Provides
    @Singleton
    fun provideN8nApiClient(
        okHttpClient: OkHttpClient
    ): N8nApiClient = N8nApiClient(transport = OkHttpN8nTransport(okHttpClient))

    @Provides
    @Singleton
    fun provideN8nAutomationRepository(
        @ApplicationContext context: Context,
        outboxEventDao: OutboxEventDao,
        apiClient: N8nApiClient,
        processedPaymentCallbackDao: ProcessedPaymentCallbackDao
    ): N8nAutomationRepository {
        PaymentGatewayRegistry.bindPersistentStore(
            RoomPaymentCallbackIdempotencyStore(processedPaymentCallbackDao)
        )
        return N8nAutomationRepository(
            context = context,
            outboxEventDao = outboxEventDao,
            apiClient = apiClient,
            processedPaymentCallbackDao = processedPaymentCallbackDao
        )
    }

    @Provides
    @Singleton
    fun provideFirestoreDataExportService(
        db: FirebaseFirestore,
        auth: FirebaseAuth
    ): FirestoreDataExportService = FirestoreDataExportService(db = db, auth = auth)

    @Provides
    @Singleton
    fun provideTrustVerificationRepository(
        functions: FirebaseFunctions,
        auth: FirebaseAuth
    ): TrustVerificationRepository = TrustVerificationRepository(functions = functions, auth = auth)

    @Provides
    @Singleton
    fun provideFirebaseFunctions(): FirebaseFunctions = FirebaseFunctions.getInstance()

    @Provides
    @Singleton
    fun provideFirebaseStorage(): FirebaseStorage = FirebaseStorage.getInstance()

    @Provides
    @Singleton
    fun provideTrustDocumentStorageRepository(
        @ApplicationContext context: Context,
        auth: FirebaseAuth,
        db: FirebaseFirestore,
        storage: FirebaseStorage
    ): TrustDocumentStorageRepository = TrustDocumentStorageRepository(
        context = context.applicationContext,
        auth = auth,
        db = db,
        storage = storage
    )
}
