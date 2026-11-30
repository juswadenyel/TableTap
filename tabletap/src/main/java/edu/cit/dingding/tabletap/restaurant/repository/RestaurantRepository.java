package edu.cit.dingding.tabletap.restaurant.repository;
import edu.cit.dingding.tabletap.restaurant.model.Restaurant;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface RestaurantRepository extends JpaRepository<Restaurant, UUID> {
 List<Restaurant> findByActiveTrueOrderByNameAsc();
 Optional<Restaurant> findByOwnerUserId(UUID id);
}
