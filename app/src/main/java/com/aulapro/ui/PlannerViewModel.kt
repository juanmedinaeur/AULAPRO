package com.aulapro.ui

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.aulapro.data.DocumentEntity
import com.aulapro.data.PlannerRepository
import com.aulapro.domain.DocCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class PlannerViewModel(val repo: PlannerRepository) : BaseViewModel() {
    val slots = repo.slots().state()
    val cuts = repo.cuts().state()
    val events = repo.events().state()
    val tasks = repo.tasks().state()
    val notes = repo.notes().state()
    val documents = repo.documents().state()

    private fun <T> Flow<List<T>>.state(): StateFlow<List<T>> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun attach(uri: Uri, category: DocCategory, subjectId: Long?, groupId: Long?, cutId: Long?) =
        launchSafe("Documento adjuntado") {
            val file = repo.files.copy(uri)
            repo.addDocument(
                DocumentEntity(
                    name = file.name, mime = file.mime, storedName = file.storedName, size = file.size,
                    category = category.name, subjectId = subjectId, groupId = groupId, cutId = cutId,
                    addedAt = System.currentTimeMillis(),
                ),
            )
        }
}
