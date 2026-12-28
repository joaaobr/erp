package com.comercialhub.report;

import com.comercialhub.common.exception.BadRequestException;
import com.comercialhub.report.AnalyticsSupport.Period;
import com.comercialhub.report.dto.DailySalesPoint;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AnalyticsSupportTest {

    private static final Instant FROM = Instant.parse("2026-01-10T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-01-12T23:59:59Z");

    @Test
    void keepsExplicitPeriodWhenValid() {
        Period period = AnalyticsSupport.resolvePeriod(FROM, TO);

        assertThat(period.from()).isEqualTo(FROM);
        assertThat(period.to()).isEqualTo(TO);
    }

    @Test
    void defaultsToLastThirtyDaysWhenRangeIsOmitted() {
        Instant before = Instant.now();
        Period period = AnalyticsSupport.resolvePeriod(null, null);

        assertThat(period.to()).isBetween(before, Instant.now());
        assertThat(period.from()).isEqualTo(period.to().minus(Duration.ofDays(30)));
    }

    @Test
    void fillsMissingRangeFromProvidedBoundary() {
        Period onlyTo = AnalyticsSupport.resolvePeriod(null, TO);
        Instant recentFrom = Instant.now().minus(Duration.ofDays(10));
        Period onlyFrom = AnalyticsSupport.resolvePeriod(recentFrom, null);

        assertThat(onlyTo.from()).isEqualTo(TO.minus(Duration.ofDays(30)));
        assertThat(onlyTo.to()).isEqualTo(TO);
        assertThat(onlyFrom.from()).isEqualTo(recentFrom);
        assertThat(onlyFrom.to()).isBetween(recentFrom, Instant.now());
    }

    @Test
    void rejectsInvertedPeriod() {
        assertThatThrownBy(() -> AnalyticsSupport.resolvePeriod(TO, FROM))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Período inválido: a data inicial deve ser anterior ou igual à final");
    }

    @Test
    void rejectsPeriodsLongerThan366Days() {
        Instant later = FROM.plus(Duration.ofDays(366)).plusSeconds(1);

        assertThatThrownBy(() -> AnalyticsSupport.resolvePeriod(FROM, later))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("O período máximo permitido é de 366 dias");

        assertThat(AnalyticsSupport.resolvePeriod(FROM, FROM.plus(Duration.ofDays(366))).to())
                .isEqualTo(FROM.plus(Duration.ofDays(366)));
    }

    @Test
    void calculatesAverageTicketWithScaleTwo() {
        assertThat(AnalyticsSupport.averageTicket(new BigDecimal("100.00"), 3))
                .isEqualByComparingTo("33.33");
        assertThat(AnalyticsSupport.averageTicket(new BigDecimal("0.00"), 0))
                .isEqualByComparingTo("0.00")
                .hasScaleOf(2);
    }

    @Test
    void buildsDailySeriesIncludingDaysWithoutSales() {
        List<Object[]> rows = List.of(
                new Object[]{Instant.parse("2026-01-10T10:00:00Z"), new BigDecimal("33.30")},
                new Object[]{Instant.parse("2026-01-10T18:30:00Z"), new BigDecimal("66.70")},
                new Object[]{Instant.parse("2026-01-12T01:00:00Z"), new BigDecimal("15.00")}
        );

        List<DailySalesPoint> series = AnalyticsSupport.buildDailySeries(FROM, TO, rows);

        assertThat(series).hasSize(3);
        assertThat(series.get(0).date()).isEqualTo(LocalDate.of(2026, 1, 10));
        assertThat(series.get(0).salesCount()).isEqualTo(2);
        assertThat(series.get(0).revenue()).isEqualByComparingTo("100.00");
        assertThat(series.get(1).date()).isEqualTo(LocalDate.of(2026, 1, 11));
        assertThat(series.get(1).salesCount()).isZero();
        assertThat(series.get(1).revenue()).isEqualByComparingTo("0.00");
        assertThat(series.get(2).date()).isEqualTo(LocalDate.of(2026, 1, 12));
        assertThat(series.get(2).salesCount()).isEqualTo(1);
        assertThat(series.get(2).revenue()).isEqualByComparingTo("15.00");
    }

    @Test
    void convertsNullAggregateValuesToZero() {
        assertThat(AnalyticsSupport.money(null)).isEqualByComparingTo("0.00");
        assertThat(AnalyticsSupport.number(null)).isZero();
        assertThat(AnalyticsSupport.zeroMoney()).isEqualByComparingTo("0.00");
    }

    @Test
    void groupsSalesByUtcDate() {
        Instant lateNight = Instant.parse("2026-01-10T23:30:00Z");
        Instant afterMidnight = Instant.parse("2026-01-11T00:30:00Z");

        List<DailySalesPoint> series = AnalyticsSupport.buildDailySeries(
                FROM,
                Instant.parse("2026-01-11T23:59:59Z"),
                List.of(
                        new Object[]{lateNight, new BigDecimal("10.00")},
                        new Object[]{afterMidnight, new BigDecimal("20.00")}
                ));

        assertThat(series).extracting(DailySalesPoint::date).containsExactly(
                LocalDate.of(2026, 1, 10),
                LocalDate.of(2026, 1, 11));
        assertThat(series.get(0).revenue()).isEqualByComparingTo("10.00");
        assertThat(series.get(1).revenue()).isEqualByComparingTo("20.00");
        assertThat(lateNight.atZone(ZoneOffset.UTC).toLocalDate()).isEqualTo(LocalDate.of(2026, 1, 10));
    }
}
