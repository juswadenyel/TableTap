package edu.cit.dingding.tabletap.floorplan.repository;

import edu.cit.dingding.tabletap.floorplan.model.RestaurantTable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.UUID;

// This repository provides database access for restaurant tables.
public interface RestaurantTableRepository extends JpaRepository<RestaurantTable, UUID> {

    List<RestaurantTable> findByActiveTrue();

    List<RestaurantTable> findByFloorPlanFloorPlanIdAndActiveTrue(UUID floorPlanId);
    boolean existsByFloorPlanFloorPlanId(UUID floorPlanId);

    List<RestaurantTable> findByFloorPlanRestaurantIdAndActiveTrue(UUID restaurantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from RestaurantTable t where t.tableId = :id")
    java.util.Optional<RestaurantTable> findByIdForUpdate(@Param("id") UUID id);
}
