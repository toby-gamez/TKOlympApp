package com.tkolymp.shared.announcements

import kotlinx.serialization.Serializable

@Serializable
data class Author(
    val id: String? = null,
    val uJmeno: String? = null,
    val uPrijmeni: String? = null,
    val imageUrl: String? = null
)

@Serializable
data class Announcement(
    val id: String,
    val title: String? = null,
    val body: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val isSticky: Boolean = false,
    val isVisible: Boolean = false,
    val author: Author? = null,
    val imageUrl: String? = null
)

/** Newest first by creation time (the date the cards show); `updatedAt` only breaks ties. */
fun List<Announcement>.sortedNewestFirst(): List<Announcement> =
    sortedWith(compareByDescending<Announcement> { it.createdAt ?: "" }.thenByDescending { it.updatedAt ?: "" })
