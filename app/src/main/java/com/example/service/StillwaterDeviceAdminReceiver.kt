package com.example.service

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import com.example.R

/**
 * DeviceAdminReceiver used by Tamper Guard.
 * Shows a calm warning when the user attempts to deactivate Device Admin.
 */
class StillwaterDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return context.getString(R.string.device_admin_disable_warning)
    }
}
