package com.tkolymp.shared.language

import com.tkolymp.shared.danceinfo.AgeCategoryId
import com.tkolymp.shared.danceinfo.ClassCategory

/** "Tance, třídy a kategorie": static reference screen. */
data class DanceInfoStrings(
    val title: String = "Tance a třídy",
    val link: String = "Tempo tanců, třídy a věkové kategorie",
    val tempoTitle: String = "Tempo tanců",
    val barsPerMinute: String = "Taktů/min",
    val standard: String = "STT",
    val latin: String = "LAT",
    val classesTitle: String = "Tance ve třídách",
    val category: String = "Kategorie",
    val danceClass: String = "Třída",
    val combo: String = "Kombi",
    val ageTitle: String = "Věkové kategorie",
    val olderPartner: String = "Starší partner",
    val youngerPartner: String = "Mladší partner",
    val andYounger: String = "a mladší",
    val andOlder: String = "a starší",
    val yearNote: String = "Ročníky platí pro rok %d.",
    val under8: String = "Do 8 let",
    val children: String = "Děti I, II",
    val juniorsUp: String = "Junioři I a výše",
    val childrenI: String = "Děti I",
    val childrenII: String = "Děti II",
    val juniorsI: String = "Junioři I",
    val juniorsII: String = "Junioři II",
    val youth: String = "Mládež",
    val under21: String = "Do 21 let",
    val adults: String = "Dospělí",
    val seniorsI: String = "Senioři I",
    val seniorsII: String = "Senioři II",
    val seniorsIII: String = "Senioři III",
    val seniorsIV: String = "Senioři IV",
    val seniorsV: String = "Senioři V",
) {
    fun classCategory(c: ClassCategory) = when (c) {
        ClassCategory.UNDER_8 -> under8
        ClassCategory.CHILDREN -> children
        ClassCategory.JUNIORS_UP -> juniorsUp
    }

    fun ageCategory(id: AgeCategoryId) = when (id) {
        AgeCategoryId.UNDER_8 -> under8
        AgeCategoryId.CHILDREN_I -> childrenI
        AgeCategoryId.CHILDREN_II -> childrenII
        AgeCategoryId.JUNIORS_I -> juniorsI
        AgeCategoryId.JUNIORS_II -> juniorsII
        AgeCategoryId.YOUTH -> youth
        AgeCategoryId.UNDER_21 -> under21
        AgeCategoryId.ADULTS -> adults
        AgeCategoryId.SENIORS_I -> seniorsI
        AgeCategoryId.SENIORS_II -> seniorsII
        AgeCategoryId.SENIORS_III -> seniorsIII
        AgeCategoryId.SENIORS_IV -> seniorsIV
        AgeCategoryId.SENIORS_V -> seniorsV
    }
}
