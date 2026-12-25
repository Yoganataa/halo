package me.yoganata.halo.data.settings

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import me.yoganata.halo.domain.bloom.BloomActionId
import me.yoganata.halo.domain.bloom.BloomActionPolicy
import me.yoganata.halo.domain.model.BubbleAnchor
import me.yoganata.halo.domain.model.BubbleDefaults
import me.yoganata.halo.domain.model.BubbleSide
import me.yoganata.halo.domain.model.HaloSettings
import me.yoganata.halo.domain.repository.SettingsRepository

class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<HaloSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                Log.w(TAG, "Could not read settings; using defaults", error)
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map(::toSettings)
        .distinctUntilChanged()

    override suspend fun setIdleOpacity(opacity: Float) {
        val clamped = BubbleDefaults.clampIdleOpacity(opacity)
        dataStore.edit { preferences -> preferences[Keys.IDLE_OPACITY] = clamped }
    }

    override suspend fun setBubbleAnchor(anchor: BubbleAnchor) {
        val normalized = anchor.normalized()
        dataStore.edit { preferences ->
            preferences[Keys.BUBBLE_SIDE] = normalized.side.name
            preferences[Keys.BUBBLE_Y_FRACTION] = normalized.yFraction
        }
    }

    override suspend fun setBubbleWasActive(active: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.BUBBLE_WAS_ACTIVE] = active }
    }

    override suspend fun setRootModeEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.ROOT_MODE_ENABLED] = enabled }
    }

    override suspend fun setStartOnBoot(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.START_ON_BOOT] = enabled }
    }

    override suspend fun setBloomActions(actions: List<BloomActionId>) {
        dataStore.edit { preferences ->
            preferences[Keys.BLOOM_ACTIONS] = BloomActionPolicy.storageValue(actions)
        }
    }

    override suspend fun setOpenAppPackage(packageName: String?) {
        val normalized = packageName?.trim()?.takeIf { it.isNotEmpty() }
        dataStore.edit { preferences ->
            if (normalized == null) {
                preferences.remove(Keys.OPEN_APP_PACKAGE)
            } else {
                preferences[Keys.OPEN_APP_PACKAGE] = normalized
            }
        }
    }

    private fun toSettings(preferences: Preferences): HaloSettings = HaloSettings(
        idleOpacity = preferences[Keys.IDLE_OPACITY] ?: BubbleDefaults.DEFAULT_IDLE_OPACITY,
        bubbleAnchor = BubbleAnchor(
            side = BubbleSide.fromStorage(preferences[Keys.BUBBLE_SIDE]),
            yFraction = preferences[Keys.BUBBLE_Y_FRACTION] ?: BubbleDefaults.DEFAULT_Y_FRACTION,
        ),
        bubbleWasActive = preferences[Keys.BUBBLE_WAS_ACTIVE] ?: false,
        rootModeEnabled = preferences[Keys.ROOT_MODE_ENABLED] ?: false,
        startOnBoot = preferences[Keys.START_ON_BOOT] ?: false,
        bloomActions = BloomActionPolicy.parseStorage(preferences[Keys.BLOOM_ACTIONS]),
        openAppPackage = preferences[Keys.OPEN_APP_PACKAGE],
    ).normalized()

    private object Keys {
        val IDLE_OPACITY = floatPreferencesKey("idle_opacity")
        val BUBBLE_SIDE = stringPreferencesKey("bubble_side")
        val BUBBLE_Y_FRACTION = floatPreferencesKey("bubble_y_fraction")
        val BUBBLE_WAS_ACTIVE = booleanPreferencesKey("bubble_was_active")
        val ROOT_MODE_ENABLED = booleanPreferencesKey("root_mode_enabled")
        val START_ON_BOOT = booleanPreferencesKey("start_on_boot")
        val BLOOM_ACTIONS = stringPreferencesKey("bloom_actions")
        val OPEN_APP_PACKAGE = stringPreferencesKey("open_app_package")
    }

    private companion object {
        const val TAG = "HaloSettings"
    }
}
