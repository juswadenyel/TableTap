package edu.cit.dingding.tabletap.restaurant.model;

import edu.cit.dingding.tabletap.user.model.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity @Table(name="restaurant_applications") @Getter @Setter @NoArgsConstructor
public class RestaurantApplication {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @ManyToOne(optional=false) @JoinColumn(name="applicant_id", nullable=false) private User applicant;
    @Column(nullable=false) private String restaurantName;
    @Column(nullable=false, length=1000) private String address;
    @Column(length=2000) private String description;
    @Column(nullable=false) private String status="PENDING";
    @Column(nullable=false) private LocalDateTime submittedAt=LocalDateTime.now();
    private LocalDateTime reviewedAt;
    private String reviewNote;
}
