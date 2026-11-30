package edu.cit.dingding.tabletap.restaurant.model;
import jakarta.persistence.*; import lombok.Getter; import lombok.NoArgsConstructor; import lombok.Setter; import java.math.BigDecimal; import java.util.UUID;
@Entity @Table(name="menu_items") @Getter @Setter @NoArgsConstructor
public class MenuItem {
 @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
 @ManyToOne(optional=false) @JoinColumn(name="restaurant_id",nullable=false) private Restaurant restaurant;
 @Column(nullable=false) private String name; @Column(length=1000) private String description;
 @Column(columnDefinition="TEXT") private String imageUrl;
 @Column(nullable=false,precision=10,scale=2) private BigDecimal price;
 @Column(nullable=false) private boolean available=true;
}
