package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.ConsentState
import com.example.domain.VisionLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.visionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lifeos_vision_preferences"
)

interface ConsentStore {
    val consentState: Flow<ConsentState>
    val preferredLanguage: Flow<VisionLanguage>
    suspend fun setHistoryConsent(granted: Boolean)
    suspend fun setPreferredLanguage(language: VisionLanguage)
}

class ConsentPreferencesRepository(private val context: Context) : ConsentStore {

    private object Keys {
        val CONSENT_DECIDED = booleanPreferencesKey("history_consent_decided")
        val CONSENT_GRANTED = booleanPreferencesKey("history_consent_granted")
        val PREFERRED_LANGUAGE = stringPreferencesKey("preferred_language_code")
    }

    override val consentState: Flow<ConsentState> = context.visionDataStore.data.map { prefs ->
        val decided = prefs[Keys.CONSENT_DECIDED] ?: false
        val granted = prefs[Keys.CONSENT_GRANTED] ?: false
        when {
            !decided -> ConsentState.UNDECIDED
            granted -> ConsentState.GRANTED
            else -> ConsentState.DECLINED
        }
    }

    override val preferredLanguage: Flow<VisionLanguage> = context.visionDataStore.data.map { prefs ->
        VisionLanguage.fromCode(prefs[Keys.PREFERRED_LANGUAGE])
    }

    override suspend fun setHistoryConsent(granted: Boolean) {
        context.visionDataStore.edit { prefs ->
            prefs[Keys.CONSENT_DECIDED] = true
            prefs[Keys.CONSENT_GRANTED] = granted
        }
    }

    override suspend fun setPreferredLanguage(language: VisionLanguage) {
        context.visionDataStore.edit { prefs ->
            prefs[Keys.PREFERRED_LANGUAGE] = language.shortCode
        }
    }
}
