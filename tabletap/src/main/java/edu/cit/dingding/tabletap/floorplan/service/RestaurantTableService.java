package edu.cit.dingding.tabletap.floorplan.service;

import edu.cit.dingding.tabletap.floorplan.dto.TableRequest;
import edu.cit.dingding.tabletap.floorplan.model.FloorPlan;
import edu.cit.dingding.tabletap.floorplan.model.RestaurantTable;
import edu.cit.dingding.tabletap.floorplan.model.TableShape;
import edu.cit.dingding.tabletap.floorplan.repository.RestaurantTableRepository;
import edu.cit.dingding.tabletap.reservation.model.ReservationStatus;
import edu.cit.dingding.tabletap.reservation.repository.ReservationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

// This service manages restaurant tables without hard-deleting them.
@Service
public class RestaurantTableService {

    private final RestaurantTableRepository restaurantTableRepository;
    private final FloorPlanService floorPlanService;
    private final ReservationRepository reservations;

    public RestaurantTableService(
            RestaurantTableRepository restaurantTableRepository,
            FloorPlanService floorPlanService,
            ReservationRepository reservations
    ) {
        this.restaurantTableRepository = restaurantTableRepository;
        this.floorPlanService = floorPlanService;
        this.reservations = reservations;
    }

    public RestaurantTable create(TableRequest request) {
        RestaurantTable table = new RestaurantTable();
        updateFields(table, request);
        return restaurantTableRepository.save(table);
    }

    public RestaurantTable create(TableRequest request, UUID ownerId) {
        FloorPlan plan = floorPlanService.findById(request.floorPlanId()); requireOwner(plan, ownerId);
        return create(request);
    }

    public List<RestaurantTable> findAllActive() {
        return restaurantTableRepository.findByActiveTrue();
    }

    public List<RestaurantTable> findByFloorPlan(UUID floorPlanId) {
        return restaurantTableRepository.findByFloorPlanFloorPlanIdAndActiveTrue(floorPlanId);
    }

    public RestaurantTable findById(UUID id) {
        return restaurantTableRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Table not found"));
    }

    public RestaurantTable update(UUID id, TableRequest request) {
        RestaurantTable table = findById(id);
        updateFields(table, request);
        return restaurantTableRepository.save(table);
    }

    public RestaurantTable update(UUID id, TableRequest request, UUID ownerId) {
        requireOwner(findById(id).getFloorPlan(), ownerId);
        requireOwner(floorPlanService.findById(request.floorPlanId()), ownerId);
        return update(id, request);
    }

    @Transactional
    public void updatePositions(List<TablePosition> positions, UUID ownerId) {
        if (positions == null || positions.isEmpty() || positions.size() > 2)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "One or two table positions are required");
        if (positions.stream().map(TablePosition::tableId).distinct().count() != positions.size())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A table can only appear once in a position update");
        if (positions.stream().anyMatch(p -> p.positionX() < 0 || p.positionX() > 7 || p.positionY() < 0 || p.positionY() > 5))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Table positions must fit the floor plan grid");
        Map<UUID, RestaurantTable> byId = positions.stream().collect(Collectors.toMap(TablePosition::tableId, p -> findById(p.tableId())));
        UUID planId = null;
        for (TablePosition position : positions) {
            RestaurantTable table = byId.get(position.tableId()); requireOwner(table.getFloorPlan(), ownerId);
            if (planId != null && !planId.equals(table.getFloorPlan().getFloorPlanId()))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tables must be in the same floor plan to swap positions");
            planId = table.getFloorPlan().getFloorPlanId();
        }
        for (TablePosition position : positions) { RestaurantTable table = byId.get(position.tableId()); table.setPositionX(position.positionX()); table.setPositionY(position.positionY()); }
        restaurantTableRepository.saveAll(byId.values());
    }

    public record TablePosition(UUID tableId, int positionX, int positionY) {}

    public void deactivate(UUID id) {
        RestaurantTable table = findById(id);
        if (reservations.hasFutureActive(id, List.of(ReservationStatus.PENDING_PAYMENT, ReservationStatus.BOOKED, ReservationStatus.SEATED), LocalDate.now(java.time.ZoneId.of("Asia/Manila")), LocalTime.now(java.time.ZoneId.of("Asia/Manila")))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Table has future active reservations");
        }
        table.setActive(false);
        restaurantTableRepository.save(table);
    }

    public void deactivate(UUID id, UUID ownerId) { requireOwner(findById(id).getFloorPlan(), ownerId); deactivate(id); }

    private void requireOwner(FloorPlan plan, UUID ownerId) {
        // Legacy unassigned plans predate multi-restaurant ownership; retain their existing owner workflow.
        if (plan.getRestaurant() != null && !plan.getRestaurant().getOwner().getUserId().equals(ownerId))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN, "Floor plan belongs to another restaurant");
    }

    private void updateFields(RestaurantTable table, TableRequest request) {
        FloorPlan floorPlan = floorPlanService.findById(request.floorPlanId());
        table.setFloorPlan(floorPlan);
        table.setTableNumber(request.tableNumber());
        TableShape shape = request.shape() == null ? TableShape.fromCapacity(request.capacity()) : request.shape();
        table.setShape(shape);
        table.setCapacity(request.shape() == null ? request.capacity() : shape.capacity());
        table.setPositionX(request.positionX());
        table.setPositionY(request.positionY());
    }
}
