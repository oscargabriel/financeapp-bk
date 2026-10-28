package com.oscargabriel.ejemplos.arquitectura.core.infrastructure.adapter.in.web;

import com.oscargabriel.financeapp.core.domain.port.in.DescribeSharingPort;
import com.oscargabriel.ejemplos.arquitectura.core.domain.port.in.EjemploPort;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ControllerConUnPort {

	private static final int TOPE = 100;

	private final EjemploPort ejemplo = null;
	private final DescribeSharingPort sharing = null;

	public Object[] dependencias() {
		return new Object[] {ejemplo, sharing, TOPE};
	}
}
