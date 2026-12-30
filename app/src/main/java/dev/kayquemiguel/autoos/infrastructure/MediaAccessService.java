package dev.kayquemiguel.autoos.infrastructure;

import android.service.notification.NotificationListenerService;

/**
 * Grants the media session manager access through Android's user-approved
 * notification-listener mechanism. Never reads or stores notification content.
 */
public final class MediaAccessService extends NotificationListenerService {
}
