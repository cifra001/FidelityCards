package com.fidelity.cards.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "fidelity_cards")
data class FidelityCard(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val frontImagePath: String,
    val backImagePath: String,
    val companyId: Long? = null,
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "preset_companies")
data class PresetCompany(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val frontImagePath: String,
    val isActive: Boolean = true
)
