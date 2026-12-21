package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.DiaDelQuery;
import com.oscargabriel.financeapp.core.domain.port.in.ResolveExchangeRatePort;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.ExchangeRateResponse;

import reactor.core.publisher.Mono;

/**
 * La tasa de un par en una fecha (FA-120). Que las monedas esten activas lo decide el caso de uso,
 * que necesita la base; aqui solo que lleguen y el formato de la fecha.
 */
@RestController
@RequestMapping("/exchange-rates")
@AllArgsConstructor
public class ExchangeRateController {

    private final ResolveExchangeRatePort resolveExchangeRate;

    @GetMapping
    public Mono<ExchangeRateResponse> rate(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String date) {
        return Mono.defer(() -> resolveExchangeRate.resolve(
                        obligatorio(from, "from", "error.validacion.moneda-origen-obligatoria"),
                        obligatorio(to, "to", "error.validacion.moneda-destino-obligatoria"),
                        DiaDelQuery.parse(date, "date")))
                .map(ExchangeRateResponse::from);
    }

    private static String obligatorio(String valor, String campo, String clave) {
        if (valor == null || valor.isBlank()) {
            throw new DomainException(ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR, clave, campo);
        }
        return valor;
    }
}
