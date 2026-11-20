package space.altavox.universal_pos

import dagger.hilt.android.AndroidEntryPoint
import io.flutter.embedding.android.FlutterFragmentActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import space.altavox.universal_pos.data.local.AppDatabase
import space.altavox.universal_pos.data.local.HybridOutboxDao
import space.altavox.universal_pos.data.local.ProductDao
import javax.inject.Inject

/**
 * Flutter Android host activity annotated with @AndroidEntryPoint that binds
 * Hilt-managed Room DAOs and Pigeon/MethodChannel calls to the Kotlin native layer.
 */
@AndroidEntryPoint
class MainActivity : FlutterFragmentActivity() {
    @Inject
    lateinit var appDatabase: AppDatabase

    @Inject
    lateinit var productDao: ProductDao

    @Inject
    lateinit var hybridOutboxDao: HybridOutboxDao

    private val bridgeScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        val channel = MethodChannel(
            flutterEngine.dartExecutor.binaryMessenger,
            "dev.flutter.pigeon.universal_pos.host"
        )
        channel.setMethodCallHandler { call, result ->
            val args = (call.arguments as? Map<*, *>)?.entries?.associate {
                it.key.toString() to it.value
            } ?: emptyMap()
            bridgeScope.launch {
                val payload = AndroidHostBridgeRouter.dispatch(applicationContext, call.method, args)
                result.success(payload)
            }
        }
    }

    override fun onDestroy() {
        bridgeScope.cancel()
        super.onDestroy()
    }
}
