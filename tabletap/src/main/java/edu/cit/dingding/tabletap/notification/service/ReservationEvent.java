package edu.cit.dingding.tabletap.notification.service;

import edu.cit.dingding.tabletap.notification.model.NotificationType;
import java.util.UUID;

public record ReservationEvent(UUID reservationId, NotificationType type) {}
