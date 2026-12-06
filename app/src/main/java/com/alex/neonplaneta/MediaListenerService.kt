package com.alex.neonplaneta

import android.service.notification.NotificationListenerService

/**
 * Empty on purpose: Android only lets an app read the active media sessions (song title, cover,
 * play state) if it has notification access. We never read or store notifications.
 */
class MediaListenerService : NotificationListenerService()
