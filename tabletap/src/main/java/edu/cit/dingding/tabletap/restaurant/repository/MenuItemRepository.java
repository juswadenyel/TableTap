package edu.cit.dingding.tabletap.restaurant.repository;
import edu.cit.dingding.tabletap.restaurant.model.MenuItem; import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface MenuItemRepository extends JpaRepository<MenuItem,UUID>{ List<MenuItem> findByRestaurantIdAndAvailableTrue(UUID restaurantId); }
