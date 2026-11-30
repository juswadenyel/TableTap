package edu.cit.dingding.tabletap.report.dto;

import java.util.Map;

public record ReservationReportResponse(long totalBookings, double noShowRate, Map<Integer, Long> peakHours) {}
