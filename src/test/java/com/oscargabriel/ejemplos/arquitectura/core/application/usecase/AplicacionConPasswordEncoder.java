package com.oscargabriel.ejemplos.arquitectura.core.application.usecase;

import org.springframework.security.crypto.password.PasswordEncoder;

public class AplicacionConPasswordEncoder {

	private final PasswordEncoder codificador = null;

	public PasswordEncoder codificador() {
		return codificador;
	}
}
