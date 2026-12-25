package me.yoganata.halo.domain.repository

import kotlinx.coroutines.flow.Flow
import me.yoganata.halo.domain.bloom.BloomActionId
import me.yoganata.halo.domain.model.BubbleAnchor
import me.yoganata.halo.domain.model.HaloSettings

interface SettingsRepository {
    val settings: Flow<HaloSettings>

    suspend fun setIdleOpacity(opacity: Float)

    suspend fun setBubbleAnchor(anchor: BubbleAnchor)

    suspend fun setBubbleWasActive(active: Boolean)

    suspend fun setRootModeEnabled(enabled: Boolean)

    suspend fun setStartOnBoot(enabled: Boolean)

    suspend fun setBloomActions(actions: List<BloomActionId>)

    suspend fun setOpenAppPackage(packageName: String?)
}
