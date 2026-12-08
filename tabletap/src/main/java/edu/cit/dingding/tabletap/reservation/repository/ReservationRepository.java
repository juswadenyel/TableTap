package edu.cit.dingding.tabletap.reservation.repository;

import edu.cit.dingding.tabletap.reservation.model.Reservation;
import edu.cit.dingding.tabletap.reservation.model.ReservationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public interface ReservationRepository extends JpaRepository<Reservation, UUID> {
    @Query("select count(r) > 0 from Reservation r where r.table.tableId = :tableId and r.reservationDate = :date and r.status in :statuses and r.startTime < :end and :start < r.endTime and (:excludeId is null or r.reservationId <> :excludeId)")
    boolean existsOverlap(@Param("tableId") UUID tableId, @Param("date") LocalDate date,
            @Param("start") LocalTime start, @Param("end") LocalTime end,
            @Param("statuses") List<ReservationStatus> statuses, @Param("excludeId") UUID excludeId);
    List<Reservation> findByUserUserIdOrderByReservationDateDescStartTimeDesc(UUID userId);
    List<Reservation> findByReservationDateOrderByStartTimeAsc(LocalDate date);
    @Query("select r from Reservation r where r.reservationDate = :date and r.table.floorPlan.restaurant.owner.userId = :ownerId order by r.startTime asc")
    List<Reservation> findByReservationDateAndRestaurantOwnerOrderByStartTimeAsc(@Param("date") LocalDate date,
            @Param("ownerId") UUID ownerId);
    List<Reservation> findByUserUserIdAndStatusAndReservationDateGreaterThanEqual(UUID userId, ReservationStatus status, LocalDate date);
    long countByReservationDateAndStatusIn(LocalDate date, List<ReservationStatus> statuses);
    long countByUserUserIdAndStatusAndReservationDateGreaterThanEqual(UUID userId, ReservationStatus status, LocalDate date);
    @Query("select count(r) from Reservation r where r.user.userId = :userId and r.status = :status and (r.reservationDate > :date or (r.reservationDate = :date and r.startTime > :time))")
    long countUpcomingForDiner(@Param("userId") UUID userId, @Param("status") ReservationStatus status,
                               @Param("date") LocalDate date, @Param("time") LocalTime time);
    List<Reservation> findByReservationDateAndStatusIn(LocalDate date, List<ReservationStatus> statuses);

    @Query("select r from Reservation r where r.status = :status and (r.reservationDate < :date or (r.reservationDate = :date and r.startTime <= :time))")
    List<Reservation> findNoShowCandidates(@Param("status") ReservationStatus status, @Param("date") LocalDate date, @Param("time") LocalTime time);

    @Query("select count(r) > 0 from Reservation r where r.table.tableId = :tableId and r.status in :statuses and (r.reservationDate > :today or (r.reservationDate = :today and r.startTime > :now))")
    boolean hasFutureActive(@Param("tableId") UUID tableId, @Param("statuses") List<ReservationStatus> statuses,
                            @Param("today") LocalDate today, @Param("now") LocalTime now);
    List<Reservation> findByReservationDateBetween(LocalDate from, LocalDate to);
}
