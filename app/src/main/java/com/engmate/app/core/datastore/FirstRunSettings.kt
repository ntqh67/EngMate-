package com.engmate.app.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** First-run state of this device: whether the onboarding pages were seen. */
@Singleton
class FirstRunSettings @Inject constructor(private val store: DataStore<Preferences>) {
    // A read failure counts as done: better to skip the intro than to show it on every start.
    val onboardingDone: Flow<Boolean> = store.data.map { it[ONBOARDING_DONE] ?: false }.catch { emit(true) }

    suspend fun finishOnboarding() { store.edit { it[ONBOARDING_DONE] = true } }

    private companion object { val ONBOARDING_DONE = booleanPreferencesKey(PreferenceKeys.ONBOARDING_DONE) }
}
