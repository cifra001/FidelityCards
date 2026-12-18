package com.fidelity.cards.ui.main

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fidelity.cards.data.local.PresetCompanyDao
import com.fidelity.cards.data.model.FidelityCard
import com.fidelity.cards.data.model.PresetCompany
import com.fidelity.cards.data.repository.FidelityRepository
import com.fidelity.cards.utils.CompanyImporter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val repo: FidelityRepository,
    private val companyDao: PresetCompanyDao
) : ViewModel() {

    val allCards: LiveData<List<FidelityCard>>      = repo.allCards
    val favoriteCards: LiveData<List<FidelityCard>> = repo.favoriteCards
    val allCompanies: LiveData<List<PresetCompany>> = repo.allCompanies

    private val _showFav = MutableLiveData(false)
    val showFavorites: LiveData<Boolean> = _showFav

    // ── Card operations ───────────────────────────────────────────────────

    fun toggleFavorites()                         { _showFav.value = !(_showFav.value ?: false) }
    fun setShowFavorites(value: Boolean)          { _showFav.value = value }
    fun deleteCard(card: FidelityCard)          = viewModelScope.launch { repo.deleteCard(card) }
    fun updateFavorite(id: Long, fav: Boolean)  = viewModelScope.launch { repo.updateFavorite(id, fav) }
    fun updateTitle(id: Long, title: String)    = viewModelScope.launch { repo.updateTitle(id, title) }
    fun updateBackImage(id: Long, path: String) = viewModelScope.launch { repo.updateBackImage(id, path) }
    fun insertCard(card: FidelityCard)          = viewModelScope.launch { repo.insertCard(card) }
    fun insertCompany(company: PresetCompany)   = viewModelScope.launch { repo.insertCompany(company) }

    /** All cards straight from the database (not subject to the favorites filter). */
    suspend fun getAllCardsList(): List<FidelityCard> = repo.getAllCardsList()

    /** Applies a CSV import plan: first the deletions, then the insertions, in order. */
    suspend fun applyImport(toDelete: List<FidelityCard>, toInsert: List<FidelityCard>) {
        toDelete.forEach { repo.deleteCard(it) }
        toInsert.forEach { repo.insertCard(it) }
    }

    suspend fun getCompaniesSorted(): List<PresetCompany> =
        repo.getAllCompaniesList().sortedBy { it.title.lowercase() }

    // ── Company import ─────────────────────────────────────────────────────

    /** Auto-import at startup from the exchange file written by AdminApp */
    fun importCompaniesIfNeeded(context: Context) = viewModelScope.launch {
        CompanyImporter.importIfNeeded(context, companyDao)
    }
}
