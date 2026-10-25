package com.example.trafficjam.model.privacy

/** [version] is the accepted version of the privacy notice, null when the user has not agreed yet. */
data class PrivacyConsent(
    val version: Int?,
    val consentedAt: String?,
    val currentVersion: Int
) {
    val isCurrent: Boolean get() = version != null && version >= currentVersion
}

data class PrivacyConsentResponse(val consent: PrivacyConsent)

data class PrivacyConsentRequest(val version: Int)

data class DeleteAccountRequest(val password: String)
