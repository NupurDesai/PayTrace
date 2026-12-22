package com.paytrace.tx;

import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {
    record Summary(long total, BigDecimal inrAmount, Map<Types.Status, Long> byStatus) {}
    record Day(LocalDate date, long count) {}

    private final TransactionRepository repo;

    public DashboardController(TransactionRepository repo) {
        this.repo = repo;
    }

    @GetMapping("/summary")
    Summary summary() {
        Map<Types.Status, Long> byStatus = new EnumMap<>(Types.Status.class);
        for (Object[] row : repo.countByStatus()) byStatus.put((Types.Status) row[0], (Long) row[1]);
        return new Summary(repo.count(), repo.inrTotal(), byStatus);
    }

    @GetMapping("/trends")
    List<Day> trends() {
        Instant from = Instant.now().minus(14, ChronoUnit.DAYS);
        return repo.createdSince(from).stream()
                .collect(Collectors.groupingBy(i -> LocalDate.ofInstant(i, ZoneOffset.UTC),
                        TreeMap::new, Collectors.counting()))
                .entrySet().stream().map(e -> new Day(e.getKey(), e.getValue())).toList();
    }
}
