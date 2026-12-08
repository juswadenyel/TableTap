package edu.cit.dingding.tabletap.restaurant.model;

import edu.cit.dingding.tabletap.user.model.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.util.UUID;

@Entity @Table(name="restaurants") @Getter @Setter @NoArgsConstructor
public class Restaurant {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @OneToOne(optional=false) @JoinColumn(name="owner_id", nullable=false, unique=true) private User owner;
    @Column(nullable=false) private String name;
    @Column(nullable=false, length=1000) private String address;
    @Column(length=2000) private String description;
    @Column(name="featured_image_url", columnDefinition="TEXT") private String featuredImageUrl;
    @Column(nullable=false) private boolean active=true;
}
