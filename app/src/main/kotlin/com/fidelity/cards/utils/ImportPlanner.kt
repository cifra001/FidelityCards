package com.fidelity.cards.utils

import com.fidelity.cards.data.model.FidelityCard

/** How an import must treat the cards already stored in the app. */
enum class ImportMode {
    /** Delete every existing card, then import all the cards of the file. */
    REPLACE_ALL,
    /** Import only the cards whose title is not stored yet; existing cards are not touched. */
    ADD_ONLY_NEW,
    /** Keep everything; imported cards with an already used title get " 2", " 3", ... */
    KEEP_ALL
}

/**
 * Pure logic (no Android, no I/O) deciding which cards to delete and which to insert
 * when a CSV is imported. Titles are compared ignoring case and surrounding spaces.
 */
object ImportPlanner {

    /**
     * @param toDelete  existing cards to remove (and their image files)
     * @param toInsert  imported cards to add
     * @param toDiscard imported cards that will NOT be added: their image files, already
     *                  written while reading the CSV, must be removed
     */
    data class Plan(
        val toDelete: List<FidelityCard>,
        val toInsert: List<FidelityCard>,
        val toDiscard: List<FidelityCard> = emptyList()
    )

    private fun norm(title: String) = title.trim().lowercase()

    /** Number of imported cards whose title already exists among [existing]. */
    fun countDuplicates(existing: List<FidelityCard>, incoming: List<FidelityCard>): Int {
        val titles = existing.map { norm(it.title) }.toSet()
        return incoming.count { norm(it.title) in titles }
    }

    fun plan(existing: List<FidelityCard>, incoming: List<FidelityCard>, mode: ImportMode): Plan =
        when (mode) {
            ImportMode.REPLACE_ALL -> Plan(existing, incoming)

            ImportMode.ADD_ONLY_NEW -> {
                val existingTitles = existing.map { norm(it.title) }.toSet()
                val (duplicates, new) = incoming.partition { norm(it.title) in existingTitles }
                Plan(emptyList(), new, duplicates)
            }

            ImportMode.KEEP_ALL -> {
                val existingTitles = existing.map { norm(it.title) }.toSet()
                // Titles already used by the file itself are reserved up front, so a
                // renamed card can never collide with another card of the same file.
                val taken = (existingTitles + incoming.map { norm(it.title) }).toMutableSet()
                Plan(emptyList(), incoming.map { c ->
                    if (norm(c.title) in existingTitles) c.copy(title = uniqueTitle(c.title, taken))
                    else c
                })
            }
        }

    /** "Coop" -> "Coop 2" -> "Coop 3" ... first variant not in [taken]; it is added to [taken]. */
    private fun uniqueTitle(title: String, taken: MutableSet<String>): String {
        val base = title.trim()
        var n = 2
        var candidate = "$base $n"
        while (norm(candidate) in taken) { n++; candidate = "$base $n" }
        taken.add(norm(candidate))
        return candidate
    }
}
