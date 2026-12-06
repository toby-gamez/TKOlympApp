package com.tkolymp.tkolympapp

import com.tkolymp.shared.feedback.FeedbackContact
import com.tkolymp.shared.feedback.feedbackContactOf
import com.tkolymp.shared.user.CurrentUser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FeedbackContactTest {
    private fun user(first: String?, last: String?, email: String?) =
        CurrentUser(id = "1", uEmail = email, uJmeno = first, uLogin = "login", uPrijmeni = last)

    @Test
    fun nullUserGivesNoPrefill() = assertNull(feedbackContactOf(null))

    @Test
    fun joinsFirstAndLastName() =
        assertEquals(FeedbackContact("Jan Novák", "jan@club.cz"), feedbackContactOf(user("Jan", "Novák", "jan@club.cz")))

    @Test
    fun skipsBlankNamePartsAndTrimsEmail() =
        assertEquals(FeedbackContact("Novák", "jan@club.cz"), feedbackContactOf(user(" ", "Novák ", " jan@club.cz ")))

    @Test
    fun missingEmailBecomesEmpty() =
        assertEquals(FeedbackContact("Jan", ""), feedbackContactOf(user("Jan", null, null)))
}
