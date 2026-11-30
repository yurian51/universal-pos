package space.altavox.di

import android.content.Context
import space.altavox.data.local.OfflineSaleQueueDao
import space.altavox.nativebridge.UniversalPosNativeEngine
import space.altavox.nativebridge.pigeon.BackgroundServiceBridge
import space.altavox.nativebridge.pigeon.BiometricBridge
import space.altavox.nativebridge.pigeon.CashDrawerBridge
import space.altavox.nativebridge.pigeon.DeviceManagementBridge
import space.altavox.nativebridge.pigeon.NFCBridge
import space.altavox.nativebridge.pigeon.NativeStorageBridge
import space.altavox.nativebridge.pigeon.PaymentTerminalBridge
import space.altavox.nativebridge.pigeon.PrinterBridge
import space.altavox.nativebridge.pigeon.ScannerBridge
import space.altavox.nativebridge.services.BackgroundSyncService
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
