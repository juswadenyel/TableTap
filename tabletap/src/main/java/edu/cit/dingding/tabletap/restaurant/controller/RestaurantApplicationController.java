package edu.cit.dingding.tabletap.restaurant.controller;
import edu.cit.dingding.tabletap.restaurant.model.RestaurantApplication;
import edu.cit.dingding.tabletap.restaurant.service.RestaurantApplicationService;
import edu.cit.dingding.tabletap.user.repository.UserRepository;
import jakarta.validation.Valid; import jakarta.validation.constraints.NotBlank;
import org.springframework.security.core.annotation.AuthenticationPrincipal; import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*; import java.util.*;

@RestController @RequestMapping("/api") public class RestaurantApplicationController {
 private final RestaurantApplicationService service; private final UserRepository users;
 public RestaurantApplicationController(RestaurantApplicationService s,UserRepository u){service=s;users=u;}
 @PostMapping("/restaurant-applications") public ApplicationView apply(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody ApplyRequest request){return view(service.apply(users.findById(UUID.fromString(jwt.getSubject())).orElseThrow(),request.restaurantName(),request.address(),request.description()));}
 @GetMapping("/restaurant-applications/me") public List<ApplicationView> mine(@AuthenticationPrincipal Jwt jwt){return service.mine(UUID.fromString(jwt.getSubject())).stream().map(this::view).toList();}
 @GetMapping("/admin/restaurant-applications") public List<ApplicationView> pending(){return service.pending().stream().map(this::view).toList();}
 @PatchMapping("/admin/restaurant-applications/{id}") public ApplicationView review(@PathVariable UUID id,@Valid @RequestBody ReviewRequest request){return view(service.review(id,request.approve(),request.note()));}
 private ApplicationView view(RestaurantApplication a){return new ApplicationView(a.getId(),a.getApplicant().getFullName(),a.getApplicant().getEmail(),a.getRestaurantName(),a.getAddress(),a.getDescription(),a.getStatus(),a.getSubmittedAt(),a.getReviewedAt(),a.getReviewNote());}
 public record ApplicationView(UUID id,String applicantName,String applicantEmail,String restaurantName,String address,String description,String status,java.time.LocalDateTime submittedAt,java.time.LocalDateTime reviewedAt,String reviewNote){}
 public record ApplyRequest(@NotBlank String restaurantName,@NotBlank String address,String description){}
 public record ReviewRequest(boolean approve,String note){}
}
