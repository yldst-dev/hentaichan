package com.hentaichan.app.domain.model

enum class ReadMode {
    RTL,
    LTR,
    VERTICAL,
    DOUBLE_PAGE,
}

data class ReaderSettings(
    val defaultReadMode: ReadMode = ReadMode.RTL,
    val volumeKeyNavigation: Boolean = true,
    val invertTapZones: Boolean = false,
    val autoCropMargins: Boolean = false,
    val keepScreenOn: Boolean = true,
    val autoDoublePageOnUnfold: Boolean = true,
)

data class PrivacySettings(
    val flagSecureEnabled: Boolean = true,
    val incognitoMode: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val hasPinConfigured: Boolean = false,
) {
    val isAppLockEnabled: Boolean
        get() = biometricLockEnabled || hasPinConfigured
}
