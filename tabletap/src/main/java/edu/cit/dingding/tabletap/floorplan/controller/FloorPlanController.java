package edu.cit.dingding.tabletap.floorplan.controller;

import edu.cit.dingding.tabletap.floorplan.dto.FloorPlanRequest;
import edu.cit.dingding.tabletap.floorplan.model.FloorPlan;
import edu.cit.dingding.tabletap.floorplan.dto.FloorPlanResponse;
import edu.cit.dingding.tabletap.floorplan.service.FloorPlanService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

// This controller provides the API for managing floor plans.
@RestController
@RequestMapping("/api/floor-plans")
public class FloorPlanController {

    private final FloorPlanService floorPlanService;

    public FloorPlanController(FloorPlanService floorPlanService) {
        this.floorPlanService = floorPlanService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FloorPlanResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody FloorPlanRequest request) {
        return FloorPlanResponse.from(floorPlanService.create(request, UUID.fromString(jwt.getSubject())));
    }

    @GetMapping
    public List<FloorPlanResponse> findAll(@AuthenticationPrincipal Jwt jwt) {
        return floorPlanService.findAll(UUID.fromString(jwt.getSubject())).stream().map(FloorPlanResponse::from).toList();
    }

    @GetMapping("/{id}")
    public FloorPlanResponse findById(@PathVariable UUID id) {
        return FloorPlanResponse.from(floorPlanService.findById(id));
    }

    @GetMapping("/restaurant/{restaurantId}")
    public List<FloorPlanResponse> byRestaurant(@PathVariable UUID restaurantId) {
        return floorPlanService.findByRestaurant(restaurantId).stream().map(FloorPlanResponse::from).toList();
    }

    @PutMapping("/{id}")
    public FloorPlanResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody FloorPlanRequest request) {
        return FloorPlanResponse.from(floorPlanService.update(id, request, UUID.fromString(jwt.getSubject())));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        floorPlanService.delete(id, UUID.fromString(jwt.getSubject()));
    }
}
