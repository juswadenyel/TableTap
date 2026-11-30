package edu.cit.dingding.tabletap.floorplan.dto;

import edu.cit.dingding.tabletap.floorplan.model.RestaurantTable;
import java.util.UUID;

public record TableResponse(UUID tableId, UUID floorPlanId, String tableNumber, int capacity,
                            int positionX, int positionY, boolean active) {
    public static TableResponse from(RestaurantTable t) {
        return new TableResponse(t.getTableId(), t.getFloorPlan().getFloorPlanId(), t.getTableNumber(),
                t.getCapacity(), t.getPositionX(), t.getPositionY(), t.isActive());
    }
}
