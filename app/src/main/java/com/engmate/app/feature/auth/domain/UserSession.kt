package com.engmate.app.feature.auth.domain
import kotlinx.coroutines.flow.StateFlow
/** [isAdmin] comes from the account's `admin` custom claim (set with scripts/admin/firebase-admin.mjs); only admins see content management. */
data class SessionUser(val uid: String, val email: String, val suggestedName: String = "", val isAdmin: Boolean = false)
interface UserSession {
    val user: StateFlow<SessionUser?>
    val isDemo: Boolean
}
