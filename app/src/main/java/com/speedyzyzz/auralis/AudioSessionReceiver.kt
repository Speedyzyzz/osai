package com.speedyzyzz.auralis

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbManager
import android.media.audiofx.AudioEffect

class AudioSessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        AudioStateStore.init(context)
        val cur = AudioStateStore.state.value

        when (action) {
            Intent.ACTION_HEADSET_PLUG, UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                if (cur.isEnabled || cur.autoWiredProfile) {
                    AudioEngineService.rebindUsbOrHeadset(context)
                }
            }
        }
    }
}
