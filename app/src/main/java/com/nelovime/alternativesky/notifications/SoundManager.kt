package com.nelovime.alternativesky.notifications

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import com.nelovime.alternativesky.R
import com.nelovime.alternativesky.data.AppSound
import com.nelovime.alternativesky.data.SoundProfile

object SoundManager {

    private var activePlayer: MediaPlayer? = null

    fun rawResFor(sound: AppSound, profile: SoundProfile): Int? {
        return when (profile) {
            SoundProfile.SYSTEM -> null
            SoundProfile.CALM -> when (sound) {
                AppSound.WELCOME -> R.raw.calm_welcome
                AppSound.ATTENTION -> R.raw.calm_attention
                AppSound.UAV -> R.raw.calm_uav
                AppSound.CLOSE -> R.raw.calm_close
                AppSound.ALL_CLEAR -> R.raw.calm_allclear
                AppSound.AIRPORT -> R.raw.calm_airport
                AppSound.OFFLINE -> R.raw.calm_offline
            }
            SoundProfile.TACTICAL -> when (sound) {
                AppSound.WELCOME -> R.raw.calm_welcome
                AppSound.ATTENTION -> R.raw.crisp_attention
                AppSound.UAV -> R.raw.crisp_uav
                AppSound.CLOSE -> R.raw.crisp_close
                AppSound.ALL_CLEAR -> R.raw.crisp_allclear
                AppSound.AIRPORT -> R.raw.crisp_airport
                AppSound.OFFLINE -> R.raw.crisp_offline
            }
        }
    }

    fun soundUriFor(context: Context, sound: AppSound, profile: SoundProfile): Uri {
        val resId = rawResFor(sound, profile)
        return if (resId != null) {
            Uri.parse("android.resource://${context.packageName}/$resId")
        } else {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }
    }

    fun playPreview(context: Context, sound: AppSound, profile: SoundProfile, volume: Float = 0.78f) {
        stopCurrent()
        val vol = volume.coerceIn(0.05f, 1f)
        if (profile == SoundProfile.SYSTEM) {
            runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val ringtone = RingtoneManager.getRingtone(context, uri)
                ringtone?.play()
            }
            return
        }

        val resId = rawResFor(sound, profile) ?: return
        runCatching {
            val mp = MediaPlayer()
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            mp.setAudioAttributes(attrs)
            val afd = context.resources.openRawResourceFd(resId)
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.setVolume(vol, vol)
            mp.setOnCompletionListener { player ->
                if (activePlayer === player) activePlayer = null
                runCatching { player.release() }
            }
            mp.setOnErrorListener { player, _, _ ->
                if (activePlayer === player) activePlayer = null
                runCatching { player.release() }
                true
            }
            mp.setOnPreparedListener { it.start() }
            activePlayer = mp
            mp.prepareAsync()
        }
    }

    fun stopCurrent() {
        val p = activePlayer ?: return
        activePlayer = null
        runCatching {
            if (p.isPlaying) p.stop()
            p.release()
        }
    }
}
