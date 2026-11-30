package edu.cit.dingding.tabletap.dashboard.dto;

import java.util.List;
import java.util.Map;

public record DashboardResponse(String role, String welcomeMessage, String fullName, List<String> features, Map<String, Long> metrics) {}
