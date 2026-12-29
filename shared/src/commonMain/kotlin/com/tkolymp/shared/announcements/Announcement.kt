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
    val imageUrl: String? = null,
    /** Backend status (DRAFT, SCHEDULED, PUBLISHED, ARCHIVED); editors also see announcements that are not out yet. */
    val status: String? = null,
    val scheduledSince: String? = null,
    /** Files attached on purpose, without the pictures placed in the text. */
    val files: List<AttachedFile> = emptyList()
)

@Serializable
data class AttachedFile(val name: String, val url: String, val isImage: Boolean = false)

/** Newest first by creation time (the date the cards show); `updatedAt` only breaks ties. */
fun List<Announcement>.sortedNewestFirst(): List<Announcement> =
    sortedWith(compareByDescending<Announcement> { it.createdAt ?: "" }.thenByDescending { it.updatedAt ?: "" })
