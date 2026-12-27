package com.hentaichan.app.domain.viewer

import com.hentaichan.app.domain.model.ReadMode

object ViewerReadModeResolver {

    fun resolve(
        selectedMode: ReadMode,
        manualOverrideMode: ReadMode?,
        autoDoublePageOnUnfold: Boolean,
        supportsAutoDoublePage: Boolean,
    ): ReadMode {
        if (manualOverrideMode != null) {
            return manualOverrideMode
        }
        if (
            autoDoublePageOnUnfold &&
            supportsAutoDoublePage &&
            (selectedMode == ReadMode.RTL || selectedMode == ReadMode.LTR)
        ) {
            return ReadMode.DOUBLE_PAGE
        }
        return selectedMode
    }
}
