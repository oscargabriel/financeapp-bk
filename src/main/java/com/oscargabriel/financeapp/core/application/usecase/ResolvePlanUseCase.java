package com.oscargabriel.financeapp.core.application.usecase;

import java.time.Clock;
import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import com.oscargabriel.financeapp.core.domain.model.Courtesy;
import com.oscargabriel.financeapp.core.domain.model.Plan;
import com.oscargabriel.financeapp.core.domain.port.in.ResolvePlanPort;
import com.oscargabriel.financeapp.core.domain.port.out.CourtesyQueryPort;

import reactor.core.publisher.Mono;

@Service
@AllArgsConstructor
public class ResolvePlanUseCase implements ResolvePlanPort {

    private final CourtesyQueryPort cortesias;
    private final Clock clock;

    @Override
    public Mono<Plan> effective(UUID userId) {
        return Mono.defer(() -> cortesias.findByUserId(userId))
                .filter((Courtesy cortesia) -> cortesia.activeAt(clock.instant()))
                .map(cortesia -> Plan.PAID)
                .defaultIfEmpty(Plan.FREE);
    }
}
