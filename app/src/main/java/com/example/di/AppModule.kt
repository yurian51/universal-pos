package com.example.di

import android.content.Context
import com.example.R
import com.example.data.automation.LocalEventBus
import com.example.data.automation.N8nApiClient
import com.example.data.automation.N8nAutomationRepository
import com.example.data.automation.N8nClientManager
import com.example.data.automation.OkHttpN8nTransport
import com.example.data.export.FirestoreDataExportService
import com.example.data.local.EventDao
import com.example.data.local.OutboxEventDao
import com.example.data.local.PosDatabase
import com.example.data.remote.EngineRepository
import com.example.data.remote.PosRepository
import com.example.nativebridge.services.BackgroundSyncService
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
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
        return FirebaseFirestore.getInstance(databaseId)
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
        apiClient: N8nApiClient
    ): N8nAutomationRepository = N8nAutomationRepository(
        context = context,
        outboxEventDao = outboxEventDao,
        apiClient = apiClient
    )

    @Provides
    @Singleton
    fun provideFirestoreDataExportService(
        db: FirebaseFirestore,
        auth: FirebaseAuth
    ): FirestoreDataExportService = FirestoreDataExportService(db = db, auth = auth)
}
