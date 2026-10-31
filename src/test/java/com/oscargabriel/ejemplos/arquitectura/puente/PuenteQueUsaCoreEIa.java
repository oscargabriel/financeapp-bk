package com.oscargabriel.ejemplos.arquitectura.puente;

import com.oscargabriel.ejemplos.arquitectura.core.domain.port.in.EjemploPort;
import com.oscargabriel.ejemplos.arquitectura.ia.domain.port.in.EjemploIaPort;

public class PuenteQueUsaCoreEIa {

	private final EjemploPort delCore = null;
	private final EjemploIaPort deIa = null;

	public Object[] puertos() {
		return new Object[] {delCore, deIa};
	}
}
