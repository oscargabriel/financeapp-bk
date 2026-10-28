package com.oscargabriel.ejemplos.arquitectura.core.infrastructure.adapter.in.web;

import com.oscargabriel.ejemplos.arquitectura.core.domain.port.in.EjemploPort;
import com.oscargabriel.ejemplos.arquitectura.core.domain.port.in.OtroEjemploPort;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ControllerConDosPorts {

	private final EjemploPort ejemplo = null;
	private final OtroEjemploPort otro = null;

	public Object[] dependencias() {
		return new Object[] {ejemplo, otro};
	}
}
