package io.github.andy250406.g2infohud

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import org.json.JSONObject

// The enabled listener component lets Android expose active media sessions to the companion.
class HudMediaAccess : NotificationListenerService()

internal data class NowPlaying(val title: String, val artist: String?) {
    fun json() = JSONObject().put("title", title).put("artist", artist ?: JSONObject.NULL)

    companion object {
        const val supported = BuildConfig.BUILD_TYPE != "basic"
        fun hasAccess(context: Context): Boolean =
            context.getSystemService(NotificationManager::class.java)
                .isNotificationListenerAccessGranted(ComponentName(context, HudMediaAccess::class.java))

        fun read(context: Context): NowPlaying? {
            if (!hasAccess(context)) return null
            val listener = ComponentName(context, HudMediaAccess::class.java)
            return try {
                context.getSystemService(MediaSessionManager::class.java).getActiveSessions(listener)
                    .asSequence()
                    .filter { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                    .mapNotNull { session ->
                        val metadata = session.metadata ?: return@mapNotNull null
                        val title = metadata.label(MediaMetadata.METADATA_KEY_TITLE)
                            ?: metadata.label(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                            ?: return@mapNotNull null
                        val artist = metadata.label(MediaMetadata.METADATA_KEY_ARTIST)
                            ?: metadata.label(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                            ?: metadata.label(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                        NowPlaying(title, artist)
                    }
                    .firstOrNull()
            } catch (_: SecurityException) {
                // Access can be revoked between the permission check and the session query.
                null
            }
        }

        private fun MediaMetadata.label(key: String): String? =
            getText(key)?.toString()?.trim()?.take(256)?.takeIf { it.isNotEmpty() }
    }
}
