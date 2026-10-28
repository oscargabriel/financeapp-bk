package com.oscargabriel.ejemplos.arquitectura.core.infrastructure.adapter.in.web;

import com.oscargabriel.ejemplos.arquitectura.core.application.usecase.CoreQueUsaIa;
import com.oscargabriel.ejemplos.arquitectura.core.domain.port.in.EjemploPort;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ControllerConAdapter {

	private final EjemploPort ejemplo = null;
	private final CoreQueUsaIa adapter = null;

	public Object[] dependencias() {
		return new Object[] {ejemplo, adapter};
	}
}
