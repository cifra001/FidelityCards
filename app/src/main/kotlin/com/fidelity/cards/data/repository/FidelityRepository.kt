package com.fidelity.cards.data.repository

import androidx.lifecycle.LiveData
import com.fidelity.cards.data.local.FidelityCardDao
import com.fidelity.cards.data.local.PresetCompanyDao
import com.fidelity.cards.data.model.FidelityCard
import com.fidelity.cards.data.model.PresetCompany
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FidelityRepository @Inject constructor(
    private val cardDao: FidelityCardDao,
    private val companyDao: PresetCompanyDao
) {
    val allCards: LiveData<List<FidelityCard>>      = cardDao.getAllCards()
    val favoriteCards: LiveData<List<FidelityCard>> = cardDao.getFavoriteCards()
    val allCompanies: LiveData<List<PresetCompany>> = companyDao.getAllCompanies()

    suspend fun getAllCardsList()                    = cardDao.getAllCardsList()
    suspend fun getCardById(id: Long)               = cardDao.getCardById(id)
    suspend fun insertCard(card: FidelityCard)      = cardDao.insertCard(card)
    suspend fun updateCard(card: FidelityCard)      = cardDao.updateCard(card)
    suspend fun deleteCard(card: FidelityCard)      = cardDao.deleteCard(card)
    suspend fun updateTitle(id: Long, t: String)    = cardDao.updateTitle(id, t)
    suspend fun updateBackImage(id: Long, p: String)= cardDao.updateBackImage(id, p)
    suspend fun updateFavorite(id: Long, f: Boolean)= cardDao.updateFavorite(id, f)

    suspend fun getAllCompaniesList()               = companyDao.getAllCompaniesList()
    suspend fun insertCompany(c: PresetCompany)    = companyDao.insertCompany(c)
    suspend fun updateCompany(c: PresetCompany)    = companyDao.updateCompany(c)
    suspend fun deleteCompany(c: PresetCompany)    = companyDao.deleteCompany(c)
}
