package com.oscargabriel.financeapp.core.application.usecase;

import java.time.Clock;
import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import com.oscargabriel.financeapp.core.domain.model.Plan;
import com.oscargabriel.financeapp.core.domain.port.in.ResolvePlanPort;
import com.oscargabriel.financeapp.core.domain.port.out.PlanQueryPort;

import reactor.core.publisher.Mono;

@Service
@AllArgsConstructor
public class ResolvePlanUseCase implements ResolvePlanPort {

    private final PlanQueryPort planes;
    private final Clock clock;

    @Override
    public Mono<Plan> effective(UUID userId) {
        return Mono.defer(() -> planes.findByUserId(userId))
                .map(guardado -> guardado.effectiveAt(clock.instant()))
                .defaultIfEmpty(Plan.FREE);
    }
}
