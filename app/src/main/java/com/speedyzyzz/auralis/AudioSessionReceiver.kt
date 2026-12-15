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
            AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0)
                if (sessionId > 0 && cur.isEnabled) {
                    AudioEngineService.attachSession(context, sessionId)
                }
            }
            AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0)
                if (sessionId > 0 && cur.isEnabled) {
                    AudioEngineService.detachSession(context, sessionId)
                }
            }
            Intent.ACTION_HEADSET_PLUG, UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                if (cur.isEnabled || cur.autoWiredProfile) {
                    AudioEngineService.rebindUsbOrHeadset(context)
                }
            }
        }
    }
}
