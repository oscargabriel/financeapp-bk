package com.oscargabriel.ejemplos.arquitectura.core.application.usecase;

import org.springframework.web.server.ServerWebExchange;

public class AplicacionConWeb {

	private final ServerWebExchange intercambio = null;

	public ServerWebExchange intercambio() {
		return intercambio;
	}
}
