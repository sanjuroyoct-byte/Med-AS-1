package com.example.ui.pharma

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.MedAsLearningDao
import com.example.data.local.PharmaMasteryEntity
import com.example.data.local.StudySessionLogEntity
import com.example.data.pharma.DrugProfile
import com.example.data.pharma.PharmacologyCatalogProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class PharmacologyUiState(
    val selectedSystem: String = "All",
    val searchQuery: String = "",
    val bookmarkedOnly: Boolean = false,
    val unmasteredOnly: Boolean = false,
    val drugs: List<DrugProfile> = PharmacologyCatalogProvider.drugs,
    val masteryByDrugId: Map<String, PharmaMasteryEntity> = emptyMap()
) {
    val totalDrugsCount: Int get() = PharmacologyCatalogProvider.drugs.size
    val masteredCount: Int get() = masteryByDrugId.values.count { it.isMastered }
    val bookmarkedCount: Int get() = masteryByDrugId.values.count { it.isBookmarked }
}

class PharmacologyViewModel(
    private val learningDao: MedAsLearningDao
) : ViewModel() {

    private val systemFlow = MutableStateFlow("All")
    private val queryFlow = MutableStateFlow("")
    private val bookmarkedOnlyFlow = MutableStateFlow(false)
    private val unmasteredOnlyFlow = MutableStateFlow(false)
    private var masteredEventsCount = 0

    private val filterFlow = combine(
        systemFlow,
        queryFlow,
        bookmarkedOnlyFlow,
        unmasteredOnlyFlow
    ) { sys, query, bookmarked, unmastered ->
        FilterParams(sys, query, bookmarked, unmastered)
    }

    val uiState: StateFlow<PharmacologyUiState> = combine(
        filterFlow,
        learningDao.observePharmaMastery()
    ) { filter, masteryList ->
        val masteryMap = masteryList.associateBy { it.drugId }
        val q = filter.query.trim().lowercase()
        val filtered = PharmacologyCatalogProvider.drugs.filter { drug ->
            val sysOk = filter.system == "All" || drug.system.equals(filter.system, ignoreCase = true)
            val queryOk = q.isEmpty() ||
                drug.name.lowercase().contains(q) ||
                drug.drugClass.lowercase().contains(q) ||
                drug.moa.lowercase().contains(q) ||
                drug.clinicalUses.lowercase().contains(q) ||
                drug.antidoteOrPearl.lowercase().contains(q)
            val state = masteryMap[drug.id]
            val bookmarkedOk = !filter.bookmarkedOnly || (state?.isBookmarked == true)
            val unmasteredOk = !filter.unmasteredOnly || (state?.isMastered != true)
            sysOk && queryOk && bookmarkedOk && unmasteredOk
        }
        PharmacologyUiState(
            selectedSystem = filter.system,
            searchQuery = filter.query,
            bookmarkedOnly = filter.bookmarkedOnly,
            unmasteredOnly = filter.unmasteredOnly,
            drugs = filtered,
            masteryByDrugId = masteryMap
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PharmacologyUiState()
    )

    fun selectSystem(system: String) {
        systemFlow.value = system
    }

    fun updateSearchQuery(query: String) {
        queryFlow.value = query
    }

    fun toggleBookmarkedOnly() {
        bookmarkedOnlyFlow.value = !bookmarkedOnlyFlow.value
    }

    fun toggleUnmasteredOnly() {
        unmasteredOnlyFlow.value = !unmasteredOnlyFlow.value
    }

    fun toggleMastered(drug: DrugProfile) {
        viewModelScope.launch {
            val existing = learningDao.getPharmaMasteryByIdSync(drug.id)
            val nowMastered = !(existing?.isMastered ?: false)
            val now = System.currentTimeMillis()
            learningDao.upsertPharmaMastery(
                PharmaMasteryEntity(
                    drugId = drug.id,
                    drugClass = drug.drugClass,
                    isMastered = nowMastered,
                    isBookmarked = existing?.isBookmarked ?: false,
                    updatedAtEpochMs = now
                )
            )
            if (nowMastered) {
                masteredEventsCount += 1
                if (masteredEventsCount % 2 == 0) {
                    learningDao.insertStudySessionLog(
                        StudySessionLogEntity(
                            id = UUID.randomUUID().toString(),
                            moduleType = "PHARMACOLOGY",
                            subjectName = "Pharmacology",
                            durationMinutes = 5,
                            loggedDateEpochDay = now / 86_400_000L,
                            createdAtEpochMs = now,
                            synced = false
                        )
                    )
                }
            }
        }
    }

    fun toggleBookmarked(drug: DrugProfile) {
        viewModelScope.launch {
            val existing = learningDao.getPharmaMasteryByIdSync(drug.id)
            val nowBookmarked = !(existing?.isBookmarked ?: false)
            learningDao.upsertPharmaMastery(
                PharmaMasteryEntity(
                    drugId = drug.id,
                    drugClass = drug.drugClass,
                    isMastered = existing?.isMastered ?: false,
                    isBookmarked = nowBookmarked,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            )
        }
    }

    private data class FilterParams(
        val system: String,
        val query: String,
        val bookmarkedOnly: Boolean,
        val unmasteredOnly: Boolean
    )

    class Factory(
        private val learningDao: MedAsLearningDao
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PharmacologyViewModel(learningDao) as T
        }
    }
}
