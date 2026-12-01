package com.example.scrollblock.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.scrollblock.preferences.BlockPreferences
import com.example.scrollblock.service.ShortBanTileService
import com.example.scrollblock.widget.ShortBanWidgetUpdater

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        Log.i("BootReceiver", "ShortBan received system broadcast: $action")

        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == "com.htc.intent.action.QUICKBOOT_POWERON"
        ) {
            val prefs = BlockPreferences.getInstance(context)
            ShortBanTileService.syncTile(context)
            ShortBanWidgetUpdater.updateAllWidgets(context)
            Log.i("BootReceiver", "ShortBan initialized. Protection active: ${prefs.isProtectionActiveSync()}, Total: ${prefs.getTotalBlockedCountSync()}")
        }
    }
}
