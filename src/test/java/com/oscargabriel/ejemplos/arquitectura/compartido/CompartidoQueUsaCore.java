package com.oscargabriel.ejemplos.arquitectura.compartido;

import com.oscargabriel.ejemplos.arquitectura.core.domain.port.in.EjemploPort;

public class CompartidoQueUsaCore {

	private final EjemploPort delCore = null;

	public EjemploPort delCore() {
		return delCore;
	}
}
