package edu.cit.dingding.tabletap.floorplan.service;

import edu.cit.dingding.tabletap.floorplan.dto.FloorPlanRequest;
import edu.cit.dingding.tabletap.floorplan.model.FloorPlan;
import edu.cit.dingding.tabletap.floorplan.repository.FloorPlanRepository;
import edu.cit.dingding.tabletap.floorplan.repository.RestaurantTableRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import edu.cit.dingding.tabletap.restaurant.repository.RestaurantRepository;
import edu.cit.dingding.tabletap.restaurant.model.Restaurant;

// This service creates and retrieves floor plans.
@Service
public class FloorPlanService {

    private final FloorPlanRepository floorPlanRepository;
    private final RestaurantTableRepository tables;
    private final RestaurantRepository restaurants;

    public FloorPlanService(FloorPlanRepository floorPlanRepository, RestaurantTableRepository tables, RestaurantRepository restaurants) {
        this.floorPlanRepository = floorPlanRepository;
        this.tables = tables;
        this.restaurants = restaurants;
    }

    public FloorPlan create(FloorPlanRequest request) {
        FloorPlan floorPlan = new FloorPlan();
        floorPlan.setName(request.name());
        floorPlan.setLayoutData(request.layoutData());
        return floorPlanRepository.save(floorPlan);
    }

    public FloorPlan create(FloorPlanRequest request, UUID ownerId) {
        Restaurant restaurant = restaurants.findByOwnerUserId(ownerId).orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Restaurant approval is required"));
        FloorPlan floorPlan = new FloorPlan(); floorPlan.setName(request.name()); floorPlan.setLayoutData(request.layoutData()); floorPlan.setRestaurant(restaurant);
        return floorPlanRepository.save(floorPlan);
    }

    public List<FloorPlan> findByRestaurant(UUID restaurantId) { return floorPlanRepository.findByRestaurantId(restaurantId); }

    public List<FloorPlan> findAll() {
        return floorPlanRepository.findAll();
    }

    public List<FloorPlan> findAll(UUID ownerId) { return floorPlanRepository.findByRestaurantOwnerUserId(ownerId); }

    public FloorPlan findById(UUID id) {
        return floorPlanRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Floor plan not found"));
    }

    public FloorPlan update(UUID id, FloorPlanRequest request) {
        FloorPlan floorPlan = findById(id);
        floorPlan.setName(request.name());
        floorPlan.setLayoutData(request.layoutData());
        return floorPlanRepository.save(floorPlan);
    }

    public FloorPlan update(UUID id, FloorPlanRequest request, UUID ownerId) {
        FloorPlan plan = findById(id);
        if (plan.getRestaurant() != null && !plan.getRestaurant().getOwner().getUserId().equals(ownerId))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Floor plan belongs to another restaurant");
        return update(id, request);
    }

    @Transactional
    public void delete(UUID id, UUID ownerId) {
        FloorPlan plan = findById(id);
        if (plan.getRestaurant() == null || !plan.getRestaurant().getOwner().getUserId().equals(ownerId))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Floor plan belongs to another restaurant");
        if (tables.existsByFloorPlanFloorPlanId(id))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Move this floor plan's tables to another plan before deleting it");
        floorPlanRepository.delete(plan);
    }
}
