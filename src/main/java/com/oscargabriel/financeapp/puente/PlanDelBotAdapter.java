package com.oscargabriel.financeapp.puente;

import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.core.domain.model.Plan;
import com.oscargabriel.financeapp.core.domain.port.in.ResolvePlanPort;
import com.oscargabriel.financeapp.telegram.domain.port.out.PlanDelBotPort;

import reactor.core.publisher.Mono;

/** Puente telegram → core (FIN-171): traduce el plan efectivo a la pregunta de si o no que le importa al bot. */
@Component
@AllArgsConstructor
public class PlanDelBotAdapter implements PlanDelBotPort {

    private final ResolvePlanPort planes;

    @Override
    public Mono<Boolean> accesoTotal(UUID usuario) {
        return planes.effective(usuario).map(plan -> plan == Plan.PAID);
    }
}
