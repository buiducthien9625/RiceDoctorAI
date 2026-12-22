package com.ricedoctor.ai.model

data class UserProfile(
    val uid: String,
    val displayName: String,
    val email: String,
    val photoUrl: String?,
    val provider: String,
    val username: String = "",
    val phone: String = ""
)

data class SyncSummary(
    val uploaded: Int,
    val downloaded: Int,
    val syncedAtMs: Long
)
