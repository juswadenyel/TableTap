package edu.cit.dingding.tabletap.floorplan.controller;

import edu.cit.dingding.tabletap.floorplan.dto.TableRequest;
import edu.cit.dingding.tabletap.floorplan.dto.TableResponse;
import edu.cit.dingding.tabletap.floorplan.service.RestaurantTableService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

// This controller provides the API for managing restaurant tables.
@RestController
@RequestMapping("/api/tables")
public class RestaurantTableController {

    private final RestaurantTableService restaurantTableService;

    public RestaurantTableController(RestaurantTableService restaurantTableService) {
        this.restaurantTableService = restaurantTableService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TableResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody TableRequest request) {
        return TableResponse.from(restaurantTableService.create(request, UUID.fromString(jwt.getSubject())));
    }

    @GetMapping
    public List<TableResponse> findActive(@RequestParam(required = false) UUID floorPlanId) {
        if (floorPlanId != null) {
            return restaurantTableService.findByFloorPlan(floorPlanId).stream().map(TableResponse::from).toList();
        }
        return restaurantTableService.findAllActive().stream().map(TableResponse::from).toList();
    }

    @GetMapping("/{id}")
    public TableResponse findById(@PathVariable UUID id) {
        return TableResponse.from(restaurantTableService.findById(id));
    }

    @PutMapping("/{id}")
    public TableResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody TableRequest request) {
        return TableResponse.from(restaurantTableService.update(id, request, UUID.fromString(jwt.getSubject())));
    }

    @PutMapping("/positions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updatePositions(@AuthenticationPrincipal Jwt jwt, @RequestBody PositionsRequest request) {
        restaurantTableService.updatePositions(request.positions(), UUID.fromString(jwt.getSubject()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deactivate(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        restaurantTableService.deactivate(id, UUID.fromString(jwt.getSubject()));
        return ResponseEntity.noContent().build();
    }

    public record PositionsRequest(List<RestaurantTableService.TablePosition> positions) {}
}
