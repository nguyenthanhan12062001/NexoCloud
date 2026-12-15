package com.nexo.cloud.an

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.nexo.cloud.an.core.backup.AutoBackupWorker
import com.nexo.cloud.an.core.backup.MetadataBackupManager
import com.nexo.cloud.an.core.data.LibraryRepository
import com.nexo.cloud.an.core.data.local.NexoDatabase
import com.nexo.cloud.an.core.data.preferences.SettingsStore
import com.nexo.cloud.an.core.sync.SyncEngine
import com.nexo.cloud.an.core.telegram.TdLibTelegramGateway
import com.nexo.cloud.an.core.telegram.TelegramAuthStateHolder
import com.nexo.cloud.an.core.telegram.TelegramGateway
import com.nexo.cloud.an.core.transfer.TransferManager
import com.nexo.cloud.an.core.update.AppUpdateChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale

class NexoCloudApp : Application() {

    lateinit var database: NexoDatabase
        private set
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var telegramGateway: TelegramGateway
        private set
    lateinit var syncEngine: SyncEngine
        private set
    lateinit var transferManager: TransferManager
        private set
    lateinit var backupManager: MetadataBackupManager
        private set
    lateinit var updateChecker: AppUpdateChecker
        private set
    lateinit var repository: LibraryRepository
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        database = NexoDatabase.getInstance(this)
        settingsStore = SettingsStore(this)
        telegramGateway = TdLibTelegramGateway(this, settingsStore)
        syncEngine = SyncEngine(
            gateway = telegramGateway,
            fileDao = database.fileDao(),
            activityDao = database.activityDao(),
            checkpointDao = database.syncCheckpointDao(),
            transferDao = database.transferDao()
        )
        transferManager = TransferManager(
            context = this,
            gateway = telegramGateway,
            fileDao = database.fileDao(),
            folderDao = database.folderDao(),
            transferDao = database.transferDao(),
            activityDao = database.activityDao(),
            autoBackupRecordDao = database.autoBackupRecordDao(),
            settingsStore = settingsStore
        )
        backupManager = MetadataBackupManager(
            context = this,
            gateway = telegramGateway,
            fileDao = database.fileDao(),
            folderDao = database.folderDao(),
            activityDao = database.activityDao(),
            settingsStore = settingsStore
        )
        updateChecker = AppUpdateChecker()
        repository = LibraryRepository(
            context = this,
            fileDao = database.fileDao(),
            folderDao = database.folderDao(),
            transferDao = database.transferDao(),
            activityDao = database.activityDao(),
            checkpointDao = database.syncCheckpointDao(),
            autoBackupRecordDao = database.autoBackupRecordDao(),
            settingsStore = settingsStore,
            gateway = telegramGateway,
            syncEngine = syncEngine,
            backupManager = backupManager
        )

        telegramGateway.initialize()

        appScope.launch {
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                AppUpdateChecker.cleanupStaleUpdateApks(this@NexoCloudApp)
            }
            val prefs = settingsStore.preferences.first()
            applyAppLocale(prefs.languageCode)
            AutoBackupWorker.syncSchedule(
                context = this@NexoCloudApp,
                enabled = prefs.autoPhotoBackupEnabled,
                wifiOnly = prefs.autoPhotoBackupWifiOnly,
                requireCharging = prefs.autoPhotoBackupRequireCharging
            )
            repository.purgeExpiredTrash(30)
        }
        TelegramAuthStateHolder.bindAutoPeerSelection(telegramGateway, settingsStore, syncEngine, backupManager)
    }

    companion object {
        val SUPPORTED_LANGUAGES = listOf("en", "vi", "zh", "in", "ja", "ko", "th", "es", "fr")

        fun applyAppLocale(languageCode: String) {
            val effectiveTag = when {
                languageCode == "system" -> {
                    val sysLang = Locale.getDefault().language
                    val normalized = if (sysLang == "id") "in" else sysLang
                    if (normalized in SUPPORTED_LANGUAGES) normalized else "en"
                }
                languageCode == "id" -> "in"
                languageCode in SUPPORTED_LANGUAGES -> languageCode
                else -> "en"
            }
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(effectiveTag))
        }
    }
}
