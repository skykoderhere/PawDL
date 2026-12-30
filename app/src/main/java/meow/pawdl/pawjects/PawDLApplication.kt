package meow.pawdl.pawjects

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.util.Log
import com.farimarwat.library.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import meow.pawdl.pawjects.data.local.PawDLDatabase
import meow.pawdl.pawjects.data.preferences.SettingsRepository
import meow.pawdl.pawjects.data.repository.DownloadRepository
import meow.pawdl.pawjects.engine.CookieStore
import meow.pawdl.pawjects.engine.YoutubeDlEngine
import meow.pawdl.pawjects.service.DownloadNotifications
import meow.pawdl.pawjects.storage.MediaExporter

sealed interface EngineInitState {
    data object Initializing : EngineInitState
    data class Ready(val version: String?, val ffmpegBundled: Boolean) : EngineInitState
    data class Failed(val message: String, val abiList: String) : EngineInitState
}

class AppContainer(application: Application) {
    val database: PawDLDatabase = PawDLDatabase.getInstance(application)
    val downloadRepository: DownloadRepository = DownloadRepository(database.downloadTaskDao())
    val settingsRepository: SettingsRepository = SettingsRepository(application)
    val cookieStore: CookieStore = CookieStore(application)
    val mediaExporter: MediaExporter = MediaExporter(application)
    val engine: YoutubeDlEngine = YoutubeDlEngine(application, cookieStore)
}

class PawDLApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _engineInitState = MutableStateFlow<EngineInitState>(EngineInitState.Initializing)
    val engineInitState: StateFlow<EngineInitState> = _engineInitState.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        createNotificationChannels()
        initializeMediaEngine()
    }

    fun initializeMediaEngine() {
        _engineInitState.value = EngineInitState.Initializing
        try {
            // Initialize YoutubeDl-Boom once with bundled FFmpeg enabled (async Job).
            YoutubeDL.init(
                applicationContext,
                withAria2c = false,
                withFfmpeg = true,
                onSuccess = {
                    val version = runCatching { container.engine.getInstalledVersion() }.getOrNull()
                    _engineInitState.value = EngineInitState.Ready(
                        version = version,
                        ffmpegBundled = true
                    )
                    Log.i(TAG, "YoutubeDl-Boom initialized (version=${version ?: "bundled"})")
                },
                onError = { error ->
                    val abis = Build.SUPPORTED_ABIS.joinToString(", ")
                    val reason = error.message?.takeIf { it.isNotBlank() } ?: error::class.java.simpleName
                    Log.e(TAG, "YoutubeDl-Boom init failed on ABI [$abis]: $reason", error)
                    _engineInitState.value = EngineInitState.Failed(
                        message = "Engine unavailable: $reason",
                        abiList = abis
                    )
                }
            )
        } catch (t: Throwable) {
            val abis = Build.SUPPORTED_ABIS.joinToString(", ")
            val reason = t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName
            Log.e(TAG, "YoutubeDl-Boom init threw on ABI [$abis]: $reason", t)
            _engineInitState.value = EngineInitState.Failed(
                message = "Engine unavailable: $reason",
                abiList = abis
            )
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                DownloadNotifications.CHANNEL_ID,
                getString(R.string.notification_channel_downloads),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_downloads_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val TAG = "PawDLApplication"
    }
}
