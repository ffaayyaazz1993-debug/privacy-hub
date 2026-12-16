package com.privacyhub.app.ui.maps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.privacyhub.app.data.db.ProjectEntity
import com.privacyhub.app.data.db.ProjectTemplateEntity
import com.privacyhub.app.data.repo.FocusMapRepository
import com.privacyhub.app.domain.template.WorkspaceTemplate
import com.privacyhub.app.domain.template.WorkspaceTemplates
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MapsViewModel(private val repo: FocusMapRepository) : ViewModel() {
    private val query = MutableStateFlow("")
    // Blank query reads the repo-level warm cache (survives this VM's death on
    // tab switch); only an explicit search pays the DAO query.
    val projects: StateFlow<List<ProjectEntity>> =
        query.flatMapLatest { q ->
            // Mind Map section never shows planner-only project groupings.
            if (q.isBlank()) repo.observeMindMaps else repo.projects.searchMindMaps(q.trim())
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setQuery(q: String) { query.value = q }
    fun createFromTemplate(title: String, template: WorkspaceTemplate, category: String,
                           onCreated: (Long) -> Unit) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val id = WorkspaceTemplates.createProject(repo, template, title, category)
            repo.saveProjectTemplate(ProjectTemplateEntity(
                projectId = id, templateId = template.id, templateVersion = template.version,
                pomodoroPresets = template.presets.joinToString(";") { "${it.label}|${it.minutes}" },
                detoxSuggestion = template.detox?.name.orEmpty()))
            onCreated(id)
        }
    }

    fun create(title: String, category: String) {
        if (title.isBlank()) return
        viewModelScope.launch { repo.createProject(title.trim(), category = category.trim()) }
    }
    fun rename(id: Long, title: String) {
        if (title.isBlank()) return
        viewModelScope.launch { repo.projects.get(id)?.let { repo.projects.update(it.copy(title = title.trim(), updatedAt = System.currentTimeMillis())) } }
    }
    fun duplicate(id: Long) { viewModelScope.launch { repo.duplicateProject(id) } }
    fun delete(id: Long) {
        viewModelScope.launch { repo.sessions.deleteByProject(id); repo.projects.deleteById(id) }
    }
}
