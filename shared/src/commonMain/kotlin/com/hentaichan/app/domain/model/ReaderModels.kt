package com.hentaichan.app.domain.model

enum class ReadMode {
    RTL,
    LTR,
    VERTICAL,
    DOUBLE_PAGE,
}

enum class ViewerBackground(val label: String, val colorArgb: Long) {
    BLACK("블랙", 0xFF000000L),
    DARK_GRAY("다크 그레이", 0xFF181A1FL),
    WHITE("화이트", 0xFFF7F8FAL),
}

enum class ReaderColorFilter(val label: String) {
    NONE("기본"),
    SEPIA("세피아"),
    GRAYSCALE("흑백"),
    INVERT("반전"),
}

enum class ImageScaleMode(val label: String) {
    FIT_SCREEN("화면 맞춤"),
    FIT_WIDTH("너비 맞춤"),
    FIT_HEIGHT("높이 맞춤"),
}

enum class ReaderOrientationLock(val label: String) {
    AUTO("자동"),
    PORTRAIT("세로 고정"),
    LANDSCAPE("가로 고정"),
}

enum class AppThemeMode(val label: String) {
    SYSTEM("시스템"),
    LIGHT("라이트"),
    DARK("다크"),
    AMOLED("AMOLED"),
}

enum class ExploreViewMode(val label: String) {
    GRID("카드"),
    COVER_GRID("표지"),
    LIST("라인"),
}

data class ReaderSettings(
    val defaultReadMode: ReadMode = ReadMode.RTL,
    val volumeKeyNavigation: Boolean = true,
    val invertVolumeKeys: Boolean = false,
    val invertTapZones: Boolean = false,
    val autoCropMargins: Boolean = false,
    val keepScreenOn: Boolean = true,
    val autoDoublePageOnUnfold: Boolean = true,
    val viewerBackground: ViewerBackground = ViewerBackground.BLACK,
    val colorFilter: ReaderColorFilter = ReaderColorFilter.NONE,
    val customBrightness: Float = -1f,
    val imageScaleMode: ImageScaleMode = ImageScaleMode.FIT_SCREEN,
    val doublePageLtr: Boolean = false,
    val doublePageShiftOffset: Boolean = false,
    val autoScrollSpeed: Int = 120,
    val orientationLock: ReaderOrientationLock = ReaderOrientationLock.AUTO,
    val appThemeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = true,
    val downloadWifiOnly: Boolean = false,
    val exploreViewMode: ExploreViewMode = ExploreViewMode.GRID,
    val exploreThumbScale: Float = 0.5f,
)

data class PrivacySettings(
    val flagSecureEnabled: Boolean = true,
    val incognitoMode: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val hasPinConfigured: Boolean = false,
    val lockTimeoutSeconds: Int = 0,
    val hideNotificationTitles: Boolean = false,
    val disguiseAppIcon: Boolean = false,
) {
    val isAppLockEnabled: Boolean
        get() = biometricLockEnabled || hasPinConfigured
}
