package com.tkolymp.shared.feedback

import com.tkolymp.shared.user.CurrentUser
import com.tkolymp.shared.user.UserService
import kotlinx.coroutines.CancellationException

/** Name and email to prefill in the feedback form. */
data class FeedbackContact(val name: String, val email: String)

/** Builds the feedback prefill from the signed-in user: "first last" (blank parts skipped) and their email. */
fun feedbackContactOf(user: CurrentUser?): FeedbackContact? {
    if (user == null) return null
    val name = listOfNotNull(user.uJmeno, user.uPrijmeni)
        .map(String::trim)
        .filter(String::isNotEmpty)
        .joinToString(" ")
    return FeedbackContact(name = name, email = user.uEmail?.trim().orEmpty())
}

/** Loads the feedback prefill from the cached user; null when nobody is signed in or the cache can't be read. */
suspend fun loadFeedbackContact(userService: UserService): FeedbackContact? = try {
    feedbackContactOf(userService.getCachedCurrentUser())
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}
