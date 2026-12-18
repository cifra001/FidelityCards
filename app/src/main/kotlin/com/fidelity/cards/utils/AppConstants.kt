package com.fidelity.cards.utils

/**
 * Single source of truth for values that are language-independent.
 * Change these values here — they apply to every locale automatically.
 */
object AppConstants {
    /**
     * Google Play Billing product ids for "Buy me a coffee", from the smallest to the largest.
     * They must exist in Play Console (Monetize > Products > One-time products), be Active,
     * and are bought as consumable products so they can be bought again.
     * Prices and names shown to the user are read from Google Play, not from here.
     */
    val COFFEE_PRODUCT_IDS: List<String> = listOf(
        "caffe_1euro",
        "colazione_3euro",
        "pizza_10euro"
    )

    /** Google Form for user feedback. Replace the EXAMPLE id with your form id. */
    const val FEEDBACK_URL = "https://docs.google.com/forms/d/e/1FAIpQLSfEXAMPLE/viewform"

    private const val FEEDBACK_PLACEHOLDER = "EXAMPLE"

    /** False while the URL still contains the template placeholder. */
    fun isFeedbackConfigured(): Boolean = !FEEDBACK_URL.contains(FEEDBACK_PLACEHOLDER)
}
