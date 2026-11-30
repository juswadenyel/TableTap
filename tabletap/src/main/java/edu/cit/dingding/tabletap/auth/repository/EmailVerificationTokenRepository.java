package edu.cit.dingding.tabletap.auth.repository;
import edu.cit.dingding.tabletap.auth.model.EmailVerificationToken; import org.springframework.data.jpa.repository.*; import org.springframework.data.repository.query.Param; import jakarta.persistence.LockModeType; import java.util.*;
public interface EmailVerificationTokenRepository extends JpaRepository<EmailVerificationToken,UUID> {
 @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select t from EmailVerificationToken t where t.tokenHash=:hash") Optional<EmailVerificationToken> findLockedByTokenHash(@Param("hash") String hash);
 List<EmailVerificationToken> findByUserUserIdAndUsedAtIsNull(UUID userId);
}
