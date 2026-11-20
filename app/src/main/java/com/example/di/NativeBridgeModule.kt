package com.example.di

import android.content.Context
import com.example.data.local.OfflineSaleQueueDao
import com.example.nativebridge.UniversalPosNativeEngine
import com.example.nativebridge.pigeon.BackgroundServiceBridge
import com.example.nativebridge.pigeon.BiometricBridge
import com.example.nativebridge.pigeon.CashDrawerBridge
import com.example.nativebridge.pigeon.DeviceManagementBridge
import com.example.nativebridge.pigeon.NFCBridge
import com.example.nativebridge.pigeon.NativeStorageBridge
import com.example.nativebridge.pigeon.PaymentTerminalBridge
import com.example.nativebridge.pigeon.PrinterBridge
import com.example.nativebridge.pigeon.ScannerBridge
import com.example.nativebridge.services.BackgroundSyncService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NativeBridgeModule {

    @Provides
    @Singleton
    fun provideUniversalPosNativeEngine(
        @ApplicationContext context: Context,
        offlineSaleQueueDao: OfflineSaleQueueDao
    ): UniversalPosNativeEngine = UniversalPosNativeEngine(
        context = context,
        offlineSaleQueueDao = offlineSaleQueueDao
    )

    @Provides
    fun providePrinterBridge(engine: UniversalPosNativeEngine): PrinterBridge = engine.printerBridge

    @Provides
    fun provideScannerBridge(engine: UniversalPosNativeEngine): ScannerBridge = engine.scannerBridge

    @Provides
    fun provideCashDrawerBridge(engine: UniversalPosNativeEngine): CashDrawerBridge = engine.cashDrawerBridge

    @Provides
    fun provideNfcBridge(engine: UniversalPosNativeEngine): NFCBridge = engine.nfcBridge

    @Provides
    fun providePaymentTerminalBridge(engine: UniversalPosNativeEngine): PaymentTerminalBridge =
        engine.paymentTerminalBridge

    @Provides
    fun provideDeviceManagementBridge(engine: UniversalPosNativeEngine): DeviceManagementBridge =
        engine.deviceManagementBridge

    @Provides
    fun provideBiometricBridge(engine: UniversalPosNativeEngine): BiometricBridge = engine.biometricBridge

    @Provides
    fun provideBackgroundServiceBridge(engine: UniversalPosNativeEngine): BackgroundServiceBridge =
        engine.backgroundServiceBridge

    @Provides
    fun provideNativeStorageBridge(engine: UniversalPosNativeEngine): NativeStorageBridge =
        engine.nativeStorageBridge

    @Provides
    @Singleton
    fun provideBackgroundSyncService(
        @ApplicationContext context: Context
    ): BackgroundSyncService = BackgroundSyncService(context)
}
