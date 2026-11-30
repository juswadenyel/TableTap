package edu.cit.dingding.tabletap.floorplan.dto;

import edu.cit.dingding.tabletap.floorplan.model.FloorPlan;
import java.time.LocalDateTime;
import java.util.UUID;

public record FloorPlanResponse(UUID floorPlanId, String name, String layoutData, LocalDateTime createdAt) {
    public static FloorPlanResponse from(FloorPlan f) { return new FloorPlanResponse(f.getFloorPlanId(), f.getName(), f.getLayoutData(), f.getCreatedAt()); }
}
