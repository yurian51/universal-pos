package com.example.di

import android.content.Context
import com.example.R
import com.example.data.local.PosDatabase
import com.example.data.remote.EngineRepository
import com.example.data.remote.PosRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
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
    fun providePosRepository(
        db: FirebaseFirestore,
        localDb: PosDatabase,
        auth: FirebaseAuth
    ): PosRepository = PosRepository(db = db, localDb = localDb, auth = auth)

    @Provides
    @Singleton
    fun provideEngineRepository(
        posRepository: PosRepository
    ): EngineRepository = posRepository.engineRepo
}
