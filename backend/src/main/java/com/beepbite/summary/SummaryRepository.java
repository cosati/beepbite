package com.beepbite.summary;

import com.beepbite.targets.Nutrient;
import com.beepbite.targets.TargetPeriod;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Sums the nutrients of a time range in SQL and joins the targets. */
@Repository
public class SummaryRepository {
    /**
     * One row per nutrient, in {@link Nutrient} order. Each entry contributes amount x per-100
     * value / 100. Entries whose product lacks the value are counted, not guessed.
     */
    private static final String NUTRIENT_SQL = """
            WITH nutrient (name, position) AS (VALUES %s),
            consumed AS (
                SELECT v.name,
                       SUM(e.amount * v.per_100 / 100) AS total,
                       COUNT(*) FILTER (WHERE v.per_100 IS NULL) AS without_value
                FROM consumption_entry e
                JOIN product p ON p.id = e.product_id
                CROSS JOIN LATERAL (VALUES %s) AS v (name, per_100)
                WHERE e.consumed_at >= :from AND e.consumed_at < :to
                GROUP BY v.name
            )
            SELECT n.name,
                   -- Same statement as the sums, so both see the same entries.
                   (SELECT COUNT(*) FROM consumption_entry
                    WHERE consumed_at >= :from AND consumed_at < :to) AS entry_count,
                   ROUND(COALESCE(c.total, 0), 2) AS consumed,
                   COALESCE(c.without_value, 0) AS without_value,
                   t.min_value,
                   t.max_value
            FROM nutrient n
            LEFT JOIN consumed c ON c.name = n.name
            LEFT JOIN target t ON t.nutrient = n.name AND t.period = :period
            ORDER BY n.position
            """.formatted(
            // Built from enum constants only, never from request data.
            Arrays.stream(Nutrient.values())
                    .map(nutrient -> "('" + nutrient.name() + "', " + nutrient.ordinal() + ")")
                    .collect(Collectors.joining(", ")),
            Arrays.stream(Nutrient.values())
                    .map(nutrient -> "('" + nutrient.name() + "', p." + nutrient.productColumn() + ")")
                    .collect(Collectors.joining(", ")));

    private final NamedParameterJdbcTemplate jdbc;

    public SummaryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Entries and nutrients from {@code from} (inclusive) to {@code to} (exclusive), with targets. */
    public Totals sum(Instant from, Instant to, TargetPeriod period) {
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("from", OffsetDateTime.ofInstant(from, ZoneOffset.UTC))
                .addValue("to", OffsetDateTime.ofInstant(to, ZoneOffset.UTC))
                .addValue("period", period.name());
        long[] entryCount = new long[1];
        List<NutrientRow> nutrients = jdbc.query(NUTRIENT_SQL, parameters, (rs, rowNum) -> {
            entryCount[0] = rs.getLong("entry_count");
            return new NutrientRow(
                    Nutrient.valueOf(rs.getString("name")),
                    rs.getBigDecimal("consumed"),
                    rs.getLong("without_value"),
                    rs.getBigDecimal("min_value"),
                    rs.getBigDecimal("max_value"));
        });
        return new Totals(entryCount[0], nutrients);
    }

    public record Totals(long entryCount, List<NutrientRow> nutrients) {
    }

    public record NutrientRow(
            Nutrient nutrient, BigDecimal consumed, long entriesWithoutValue, BigDecimal min, BigDecimal max) {
    }
}
