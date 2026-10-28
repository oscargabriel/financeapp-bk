package com.oscargabriel.financeapp.compartido.support;

import reactor.blockhound.BlockHound;
import reactor.blockhound.integration.BlockHoundIntegration;

public class BloqueosPermitidos implements BlockHoundIntegration {

	@Override
	public void applyTo(BlockHound.Builder builder) {
		// Carga en frio del bundle de textos de error (messages*.properties) desde
		// UnauthenticatedEntryPoint en el hilo de Netty: lee del disco una vez por JVM.
		// Lo corrige FIN-198; al cerrarla se quita esta linea.
		builder.allowBlockingCallsInside(
				"org.springframework.context.support.ResourceBundleMessageSource", "loadBundle");
		// El WebTestClient de AssistantControllerTest arma el multipart en el hilo de Netty y Spring
		// genera el boundary con SecureRandom: en Linux (NativePRNG) lee /dev/urandom con
		// FileInputStream#readBytes; en Windows no bloquea. Es del cliente de prueba, no de main/.
		builder.allowBlockingCallsInside("org.springframework.util.MimeTypeUtils", "generateMultipartBoundary");
		// UUID.randomUUID del requestId en el hilo de Netty de cada request: en Linux (NativePRNG) lee
		// /dev/urandom con FileInputStream#readBytes; en Windows no bloquea. Lo corrige FIN-199; al
		// cerrarla se quita esta linea.
		builder.allowBlockingCallsInside(
				"com.oscargabriel.financeapp.compartido.infrastructure.config.logging.LoggingFilter", "filter");
	}
}
