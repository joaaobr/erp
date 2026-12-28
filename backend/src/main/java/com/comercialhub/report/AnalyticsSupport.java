package com.comercialhub.report;

import com.comercialhub.common.exception.BadRequestException;
import com.comercialhub.report.dto.DailySalesPoint;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class AnalyticsSupport {

    private static final Duration DEFAULT_RANGE = Duration.ofDays(30);
    private static final Duration MAX_RANGE = Duration.ofDays(366);

    private AnalyticsSupport() {
    }

    public static Period resolvePeriod(Instant from, Instant to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BadRequestException("Período inválido: a data inicial deve ser anterior ou igual à final");
        }
        Instant now = Instant.now();
        Instant resolvedTo = to != null ? to : (from != null && from.isAfter(now) ? from : now);
        Instant resolvedFrom = from != null ? from : resolvedTo.minus(DEFAULT_RANGE);
        if (Duration.between(resolvedFrom, resolvedTo).compareTo(MAX_RANGE) > 0) {
            throw new BadRequestException("O período máximo permitido é de 366 dias");
        }
        return new Period(resolvedFrom, resolvedTo);
    }

    public static BigDecimal money(Object value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(2);
        }
        return ((BigDecimal) value).setScale(2, RoundingMode.HALF_UP);
    }

    public static long number(Object value) {
        return value == null ? 0L : ((Number) value).longValue();
    }

    public static BigDecimal zeroMoney() {
        return BigDecimal.ZERO.setScale(2);
    }

    public static BigDecimal averageTicket(BigDecimal revenue, long salesCount) {
        if (salesCount <= 0) {
            return zeroMoney();
        }
        return revenue.divide(BigDecimal.valueOf(salesCount), 2, RoundingMode.HALF_UP);
    }

    public static List<DailySalesPoint> buildDailySeries(Instant from, Instant to, List<Object[]> rows) {
        Map<LocalDate, BigDecimal> revenueByDay = new HashMap<>();
        Map<LocalDate, Long> countByDay = new HashMap<>();

        for (Object[] row : rows) {
            LocalDate day = ((Instant) row[0]).atZone(ZoneOffset.UTC).toLocalDate();
            revenueByDay.merge(day, money(row[1]), BigDecimal::add);
            countByDay.merge(day, 1L, Long::sum);
        }

        LocalDate start = from.atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate end = to.atZone(ZoneOffset.UTC).toLocalDate();
        List<DailySalesPoint> series = new ArrayList<>();
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            series.add(new DailySalesPoint(
                    day,
                    countByDay.getOrDefault(day, 0L),
                    revenueByDay.getOrDefault(day, zeroMoney()).setScale(2, RoundingMode.HALF_UP)));
        }
        return series;
    }

    public record Period(Instant from, Instant to) {
    }
}
