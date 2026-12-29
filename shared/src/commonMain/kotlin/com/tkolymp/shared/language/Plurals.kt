package com.tkolymp.shared.language

/**
 * Picks the grammatical form that goes with the count [n]: Ukrainian decides by the last digits
 * (21 takes [one], 22 takes [few]), the others by 1 / 2–4 / rest. Languages without a separate
 * form for 2–4 pass the same text as [few] and [many].
 */
fun pluralForm(n: Int, one: String, few: String, many: String, language: AppLanguage = AppStrings.currentLanguage): String {
    if (language == AppLanguage.UA) {
        return when {
            n % 10 == 1 && n % 100 != 11 -> one
            n % 10 in 2..4 && n % 100 !in 12..14 -> few
            else -> many
        }
    }
    return when (n) {
        1 -> one
        in 2..4 -> few
        else -> many
    }
}
