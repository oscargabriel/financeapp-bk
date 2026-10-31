package com.oscargabriel.financeapp.core.infrastructure.adapter.out.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;

import com.oscargabriel.financeapp.core.domain.model.Plan;
import com.oscargabriel.financeapp.core.domain.model.StoredPlan;
import com.oscargabriel.financeapp.core.domain.port.out.PlanQueryPort;

import reactor.core.publisher.Mono;

@Repository
@AllArgsConstructor
public class PlanR2dbcAdapter implements PlanQueryPort {

    private static final String POR_USUARIO = """
            SELECT plan, plan_ends_at
              FROM finance.users
             WHERE id = :userId
            """;

    private final DatabaseClient databaseClient;

    @Override
    public Mono<StoredPlan> findByUserId(UUID userId) {
        return databaseClient.sql(POR_USUARIO)
                .bind("userId", userId)
                .map((row, metadata) -> {
                    OffsetDateTime fin = row.get("plan_ends_at", OffsetDateTime.class);
                    return new StoredPlan(
                            Plan.valueOf(row.get("plan", String.class)),
                            fin == null ? null : fin.toInstant());
                })
                .one();
    }
}
