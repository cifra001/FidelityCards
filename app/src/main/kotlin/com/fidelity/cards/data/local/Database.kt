package com.fidelity.cards.data.local

import androidx.lifecycle.LiveData
import androidx.room.*
import com.fidelity.cards.data.model.FidelityCard
import com.fidelity.cards.data.model.PresetCompany

@Dao
interface FidelityCardDao {
    @Query("SELECT * FROM fidelity_cards ORDER BY title ASC")
    fun getAllCards(): LiveData<List<FidelityCard>>

    @Query("SELECT * FROM fidelity_cards WHERE isFavorite = 1 ORDER BY title ASC")
    fun getFavoriteCards(): LiveData<List<FidelityCard>>

    @Query("SELECT * FROM fidelity_cards ORDER BY title ASC")
    suspend fun getAllCardsList(): List<FidelityCard>

    @Query("SELECT * FROM fidelity_cards WHERE id = :id")
    suspend fun getCardById(id: Long): FidelityCard?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCard(card: FidelityCard): Long

    @Update
    suspend fun updateCard(card: FidelityCard)

    @Delete
    suspend fun deleteCard(card: FidelityCard)

    @Query("UPDATE fidelity_cards SET title = :title WHERE id = :id")
    suspend fun updateTitle(id: Long, title: String)

    @Query("UPDATE fidelity_cards SET backImagePath = :path WHERE id = :id")
    suspend fun updateBackImage(id: Long, path: String)

    @Query("UPDATE fidelity_cards SET isFavorite = :fav WHERE id = :id")
    suspend fun updateFavorite(id: Long, fav: Boolean)
}

@Dao
interface PresetCompanyDao {
    @Query("SELECT * FROM preset_companies WHERE isActive = 1 ORDER BY title ASC")
    fun getAllCompanies(): LiveData<List<PresetCompany>>

    @Query("SELECT * FROM preset_companies WHERE isActive = 1 ORDER BY title ASC")
    suspend fun getAllCompaniesList(): List<PresetCompany>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCompany(company: PresetCompany): Long

    @Update
    suspend fun updateCompany(company: PresetCompany)

    @Delete
    suspend fun deleteCompany(company: PresetCompany)
}

@Database(
    entities = [FidelityCard::class, PresetCompany::class],
    version = 1,
    exportSchema = true
)
abstract class FidelityDatabase : RoomDatabase() {
    abstract fun fidelityCardDao(): FidelityCardDao
    abstract fun presetCompanyDao(): PresetCompanyDao
}
