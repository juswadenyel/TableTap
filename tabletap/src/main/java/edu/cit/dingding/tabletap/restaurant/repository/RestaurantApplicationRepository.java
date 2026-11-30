package edu.cit.dingding.tabletap.restaurant.repository;
import edu.cit.dingding.tabletap.restaurant.model.RestaurantApplication;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface RestaurantApplicationRepository extends JpaRepository<RestaurantApplication, UUID> {
 List<RestaurantApplication> findByStatusOrderBySubmittedAtAsc(String status);
 List<RestaurantApplication> findByStatusAndApplicantEmailVerifiedTrueOrderBySubmittedAtAsc(String status);
 List<RestaurantApplication> findByApplicantUserIdOrderBySubmittedAtDesc(UUID id);
 boolean existsByApplicantUserIdAndStatus(UUID id, String status);
}
