package com.hentaichan.app.domain.security

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

object AppDisguiseManager {

    private const val DEFAULT_ALIAS = "com.hentaichan.app.MainActivityDefault"
    private const val DISGUISED_ALIAS = "com.hentaichan.app.MainActivityDisguised"

    fun setDisguised(context: Context, disguised: Boolean) {
        val pm = context.packageManager
        val enableName = if (disguised) DISGUISED_ALIAS else DEFAULT_ALIAS
        val disableName = if (disguised) DEFAULT_ALIAS else DISGUISED_ALIAS

        runCatching {
            pm.setComponentEnabledSetting(
                ComponentName(context.packageName, enableName),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            pm.setComponentEnabledSetting(
                ComponentName(context.packageName, disableName),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}
