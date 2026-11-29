package dev.couchtv.ontv

import android.service.notification.NotificationListenerService

/**
 * Only here so Android lets Couch TV read the media sessions' artwork (MediaArt): getActiveSessions needs an
 * enabled notification listener. It overrides nothing, so it reads no notification.
 */
class MediaListener : NotificationListenerService()
