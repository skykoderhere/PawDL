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
import meow.pawdl.pawjects.browser.AdBlocker
import meow.pawdl.pawjects.data.local.PawDLDatabase
import meow.pawdl.pawjects.data.preferences.SettingsRepository
import meow.pawdl.pawjects.data.repository.DownloadRepository
import meow.pawdl.pawjects.engine.CookieStore
import meow.pawdl.pawjects.engine.HttpRangeDownloader
import meow.pawdl.pawjects.engine.UrlRouter
import meow.pawdl.pawjects.engine.YoutubeDlEngine
import meow.pawdl.pawjects.service.DownloadNotifications
import meow.pawdl.pawjects.storage.MediaExporter
import meow.pawdl.pawjects.storage.ShareCacheManager
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

sealed interface EngineInitState {
    data object Initializing : EngineInitState
    data class Ready(val version: String?, val ffmpegBundled: Boolean) : EngineInitState
    data class Failed(
        val summary: String,
        val stackTrace: String,
        val abiList: String
    ) : EngineInitState
}

class AppContainer(application: Application) {
    val database: PawDLDatabase = PawDLDatabase.getInstance(application)
    val downloadRepository: DownloadRepository = DownloadRepository(database.downloadTaskDao())
    val settingsRepository: SettingsRepository = SettingsRepository(application)
    val cookieStore: CookieStore = CookieStore(application)
    val mediaExporter: MediaExporter = MediaExporter(application)
    val shareCacheManager: ShareCacheManager = ShareCacheManager(application)
    val engine: YoutubeDlEngine = YoutubeDlEngine(application, cookieStore)
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
    val urlRouter: UrlRouter = UrlRouter(httpClient)
    val httpRangeDownloader: HttpRangeDownloader = HttpRangeDownloader(httpClient)
    val adBlocker: AdBlocker = AdBlocker(application, httpClient)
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
        appScope.launch { container.shareCacheManager.cleanupStaleFiles() }
        appScope.launch { container.adBlocker.initialize() }
        initializeMediaEngine()
    }

    /**
     * YoutubeDl-Boom 1.0.24 init quirk:
     * `com.farimarwat.library.YoutubeDL` is a Kotlin object whose `init(...)` launches
     * its own background Job internally and initializes FFmpeg + aria2c together when
     * `withFfmpeg = true` and `withAria2c = true` are passed.
     */
    fun initializeMediaEngine() {
        _engineInitState.value = EngineInitState.Initializing
        try {
            YoutubeDL.init(
                applicationContext,
                withAria2c = true,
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
                    recordInitFailure(error)
                }
            )
        } catch (t: Throwable) {
            recordInitFailure(t)
        }
    }

    private fun recordInitFailure(error: Throwable) {
        val abis = Build.SUPPORTED_ABIS.joinToString(", ")
        val rootPart = error.cause?.let { cause ->
            " -> ${cause.javaClass.simpleName}: ${cause.message ?: "No message"}"
        }.orEmpty()
        val summary = "${error.javaClass.simpleName}: ${error.message ?: "No message"}$rootPart"
        val stackTrace = Log.getStackTraceString(error)
        Log.e(TAG, "YoutubeDl-Boom init failed on ABI [$abis]: $summary\n$stackTrace")
        _engineInitState.value = EngineInitState.Failed(
            summary = summary,
            stackTrace = stackTrace,
            abiList = abis
        )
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
