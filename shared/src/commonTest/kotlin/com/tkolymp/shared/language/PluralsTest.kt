package com.tkolymp.shared.language

import kotlin.test.Test
import kotlin.test.assertEquals

class PluralsTest {
    private fun form(n: Int, language: AppLanguage) = pluralForm(n, "one", "few", "many", language)

    @Test
    fun czechForms() {
        val expected = mapOf(0 to "many", 1 to "one", 2 to "few", 4 to "few", 5 to "many", 21 to "many", 22 to "many")
        expected.forEach { (n, form) -> assertEquals(form, form(n, AppLanguage.CS), "n=$n") }
    }

    @Test
    fun ukrainianForms() {
        val expected = mapOf(1 to "one", 3 to "few", 5 to "many", 11 to "many", 12 to "many", 21 to "one", 23 to "few")
        expected.forEach { (n, form) -> assertEquals(form, form(n, AppLanguage.UA), "n=$n") }
    }
}
