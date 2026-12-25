package me.yoganata.halo.di

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import me.yoganata.halo.data.action.AndroidTorchController
import me.yoganata.halo.data.apps.AndroidAppCatalog
import me.yoganata.halo.data.device.AndroidDeviceInfo
import me.yoganata.halo.data.media.AndroidMediaStore
import me.yoganata.halo.data.root.LibsuRootShell
import me.yoganata.halo.data.runtime.InMemoryBubbleStatusRepository
import me.yoganata.halo.data.runtime.InMemoryRecordingRepository
import me.yoganata.halo.data.settings.DataStoreSettingsRepository
import me.yoganata.halo.data.settings.haloSettingsDataStore
import me.yoganata.halo.data.volume.AndroidVolumeController
import me.yoganata.halo.domain.action.RootShell
import me.yoganata.halo.domain.action.TorchController
import me.yoganata.halo.domain.device.DeviceSupport
import me.yoganata.halo.domain.device.DeviceOsInfo
import me.yoganata.halo.domain.device.DeviceSupportPolicy
import me.yoganata.halo.domain.repository.BubbleStatusRepository
import me.yoganata.halo.domain.repository.RecordingRepository
import me.yoganata.halo.domain.repository.SettingsRepository
import me.yoganata.halo.domain.volume.VolumeController
import me.yoganata.halo.service.HaloNotifier
import me.yoganata.halo.service.action.ActionCoordinator

/**
 * Manual dependency container: the app has a single process and no networking layer.
 * Settings, root, torch, MediaStore, the app catalog and the action coordinator are created on
 * first use, so a boot receiver or an idle bubble never opens the camera service, package
 * catalog or root shell until the user actually invokes that feature.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    /** Outlives activity instances and the bubble service so preference writes can finish. */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val settingsRepository: SettingsRepository by lazy {
        DataStoreSettingsRepository(appContext.haloSettingsDataStore)
    }
    val bubbleStatus: BubbleStatusRepository = InMemoryBubbleStatusRepository()
    val recordingRepository: RecordingRepository = InMemoryRecordingRepository()
    val volumeController: VolumeController by lazy {
        AndroidVolumeController(appContext, applicationScope)
    }
    val rootShell: RootShell by lazy { LibsuRootShell(appContext) }
    val torchController: TorchController by lazy { AndroidTorchController(appContext) }
    val notifier: HaloNotifier by lazy { HaloNotifier(appContext) }
    val deviceInfo: DeviceOsInfo by lazy { AndroidDeviceInfo.read() }
    val deviceSupport: DeviceSupport by lazy { DeviceSupportPolicy.evaluate(deviceInfo) }
    val mediaStore: AndroidMediaStore by lazy { AndroidMediaStore(appContext) }
    val appCatalog: AndroidAppCatalog by lazy { AndroidAppCatalog(appContext) }

    val actionCoordinator: ActionCoordinator by lazy {
        ActionCoordinator(
            context = appContext,
            settingsRepository = settingsRepository,
            recordingRepository = recordingRepository,
            bubbleStatus = bubbleStatus,
            volumeController = volumeController,
            notifier = notifier,
            rootShellProvider = { rootShell },
            mediaStoreProvider = { mediaStore },
            torchControllerProvider = { torchController },
            appCatalogProvider = { appCatalog },
        )
    }
}
