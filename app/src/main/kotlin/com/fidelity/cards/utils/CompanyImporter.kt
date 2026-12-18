package com.fidelity.cards.utils

import android.content.Context
import android.util.Log
import com.fidelity.cards.data.local.PresetCompanyDao
import com.fidelity.cards.data.model.PresetCompany
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Handles automatic loading of preset companies from the exchange file
 * produced by FidelityAdmin. Called once at app startup.
 *
 * File searched in order:
 *  1. /sdcard/FidelityCards/fidelity_companies.json
 *  2. /sdcard/Documents/FidelityCards/fidelity_companies.json
 *  3. <app external files>/fidelity_companies.json
 *
 * On recent Android versions shared storage may not be readable without
 * special permissions: in that case the user can always use Menu → Import Companies.
 *
 * Companies already present (by title) are NOT duplicated.
 * Re-import is triggered only when the file is newer than the last import.
 */
object CompanyImporter {

    private const val TAG = "CompanyImporter"
    private const val PREFS = "fc_prefs"
    private const val KEY_LAST_IMPORT = "last_company_import"

    suspend fun importIfNeeded(context: Context, dao: PresetCompanyDao) {
        withContext(Dispatchers.IO) {
            val file = findExchangeFile(context) ?: return@withContext

            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val lastModified = prefs.getLong(KEY_LAST_IMPORT, 0L)
            if (file.lastModified() <= lastModified) return@withContext

            try {
                val json     = file.readText()
                val imageDir = File(context.filesDir, "images/companies")
                val imported = CompanyExchangeUtils.parseExportJson(context, json, imageDir)
                if (imported.isEmpty()) return@withContext

                val existing = dao.getAllCompaniesList().map { it.title.lowercase() }.toMutableSet()

                for (c in imported) {
                    if (existing.add(c.title.lowercase())) {
                        dao.insertCompany(PresetCompany(
                            title          = c.title,
                            frontImagePath = c.frontImagePath,
                            isActive       = c.isActive
                        ))
                    } else {
                        // Duplicate: drop the logo file that was just written, nobody uses it
                        ImageUtils.delete(c.frontImagePath)
                    }
                }

                prefs.edit().putLong(KEY_LAST_IMPORT, file.lastModified()).apply()
                Log.d(TAG, "Import complete from ${file.absolutePath}")

            } catch (e: Exception) {
                Log.e(TAG, "Import failed", e)
            }
        }
    }

    private fun findExchangeFile(context: Context): File? {
        val candidates = listOf(
            CompanyExchangeUtils.getExchangeFileOnDevice(),
            CompanyExchangeUtils.getExchangeFileInDocuments(),
            CompanyExchangeUtils.getExchangeFileInExternalAppDir(context)
        )
        return candidates.firstOrNull { f ->
            try { f.exists() && f.length() > 0 } catch (e: Exception) { false }
        }
    }
}
