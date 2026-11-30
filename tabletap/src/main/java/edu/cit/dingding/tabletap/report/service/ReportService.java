package edu.cit.dingding.tabletap.report.service;

import edu.cit.dingding.tabletap.report.dto.ReservationReportResponse;
import edu.cit.dingding.tabletap.reservation.model.ReservationStatus;
import edu.cit.dingding.tabletap.reservation.repository.ReservationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
public class ReportService {
    private final ReservationRepository reservations;
    public ReportService(ReservationRepository reservations) { this.reservations = reservations; }

    @Transactional(readOnly = true)
    public ReservationReportResponse get(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "From date must be on or before to date");
        var rows = reservations.findByReservationDateBetween(from, to);
        long total = rows.size();
        long noShows = rows.stream().filter(r -> r.getStatus() == ReservationStatus.NO_SHOW).count();
        double rate = total == 0 ? 0 : (double) noShows / total;
        Map<Integer, Long> hours = rows.stream().collect(Collectors.groupingBy(r -> r.getStartTime().getHour(), TreeMap::new, Collectors.counting()));
        return new ReservationReportResponse(total, rate, hours);
    }
}
