package edu.cit.dingding.tabletap.auth.model;
import edu.cit.dingding.tabletap.user.model.User;
import jakarta.persistence.*; import lombok.Getter; import lombok.NoArgsConstructor; import lombok.Setter;
import java.time.LocalDateTime; import java.util.UUID;
@Entity @Table(name="email_verification_tokens") @Getter @Setter @NoArgsConstructor
public class EmailVerificationToken {
 @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="user_id",nullable=false) private User user;
 @Column(nullable=false,unique=true,length=64) private String tokenHash;
 @Column(nullable=false) private LocalDateTime expiresAt;
 private LocalDateTime usedAt;
 @Column(nullable=false) private LocalDateTime createdAt=LocalDateTime.now();
}
