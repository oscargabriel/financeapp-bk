package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import java.util.Arrays;
import java.util.Locale;

import lombok.AllArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.UsuarioDelToken;
import com.oscargabriel.financeapp.core.domain.model.AccountType;
import com.oscargabriel.financeapp.core.domain.model.CategoryScope;
import com.oscargabriel.financeapp.core.domain.model.Language;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.port.in.CatalogPort;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.CatalogCategoryResponse;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.CatalogItemResponse;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.CurrencyResponse;

import reactor.core.publisher.Flux;

/**
 * Los valores validos para armar formularios (FA-59). Los tipos salen del enum sin puerto: no hay
 * persistencia ni regla que orquestar. Las categorias salen de la misma consulta que GET /categories,
 * con los alcances de CategoryScope.compatiblesCon, asi que filtro y orden coinciden por construccion.
 */
@RestController
@RequestMapping("/catalogs")
@AllArgsConstructor
public class CatalogController {

    private final CatalogPort catalogo;

    @GetMapping("/account-types")
    public Flux<CatalogItemResponse> accountTypes(Locale idioma) {
        Language language = Language.of(idioma.getLanguage());
        return Flux.fromArray(AccountType.values()).map(type -> CatalogItemResponse.from(type, language));
    }

    @GetMapping("/transaction-types")
    public Flux<CatalogItemResponse> transactionTypes(Locale idioma) {
        Language language = Language.of(idioma.getLanguage());
        return Flux.fromArray(TransactionType.values()).map(type -> CatalogItemResponse.from(type, language));
    }

    @GetMapping("/currencies")
    public Flux<CurrencyResponse> currencies(Locale idioma) {
        Language language = Language.of(idioma.getLanguage());
        return catalogo.listCurrencies().map(currency -> CurrencyResponse.from(currency, language));
    }

    @GetMapping("/categories")
    public Flux<CatalogCategoryResponse> categories(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String appliesTo) {
        return Flux.defer(() -> catalogo.listCategories(UsuarioDelToken.de(jwt), parseScope(appliesTo)))
                .map(CatalogCategoryResponse::from);
    }

    /**
     * Copia del parseo de CategoryController, que FA-59 no podia tocar: si cambia uno, cambia el otro.
     * Exacto y en mayusculas, como la columna.
     */
    private static CategoryScope parseScope(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        return Arrays.stream(CategoryScope.values())
                .filter(scope -> scope.name().equals(valor))
                .findFirst()
                .orElseThrow(() -> new DomainException(ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR,
                        "error.validacion.alcance-categoria-valores", "appliesTo"));
    }
}
