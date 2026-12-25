package me.yoganata.halo.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore

val Context.haloSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "halo_settings")
