package com.privacyhub.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.privacyhub.app.data.db.UserSettingsEntity
import com.privacyhub.app.data.repo.FocusMapRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val repo: FocusMapRepository) : ViewModel() {
    // Warm cache: the Settings tab is a bottom-nav destination whose VM dies
    // on each switch away, and the cold flow re-queried on every re-entry.
    val settings: StateFlow<UserSettingsEntity> = repo.observeSettingsWarm
    fun update(transform: (UserSettingsEntity) -> UserSettingsEntity) {
        viewModelScope.launch {
            val cur = repo.settings.get() ?: UserSettingsEntity()
            repo.settings.upsert(transform(cur))
        }
    }
}
