package com.oscargabriel.financeapp.telegram.infrastructure.adapter.out.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.ReactiveTransactionManager;
import org.springframework.transaction.reactive.TransactionalOperator;

import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.compartido.domain.model.Sha256;
import com.oscargabriel.financeapp.telegram.domain.model.PedidoDeVinculacion;
import com.oscargabriel.financeapp.telegram.domain.model.UsuarioDelBot;
import com.oscargabriel.financeapp.telegram.domain.model.Vinculacion;
import com.oscargabriel.financeapp.telegram.domain.port.out.ChatsVinculadosPort;

import io.r2dbc.spi.Row;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

/**
 * Los chats de Telegram sobre finance.users y finance.telegram_link_requests, con consultas propias del modulo y no un
 * puente al core (design.md de FIN-60, decision 1, y de FIN-206, decision 1). El core solo escribe el pedido
 * (TelegramLinkRequestR2dbcAdapter): aqui se abre, se lee y se consume. Un error se loguea solo con su tipo: el
 * mensaje de un error de la base puede llevar los parametros, y entre ellos el telefono y el token.
 */
@Component
@Slf4j
public class TelegramChatR2dbcAdapter implements ChatsVinculadosPort {

    /**
     * Vinculado = chat guardado, usuario activo y no borrado, y phone en la lista de admitidos. Es la misma
     * regla que telegram_linked en UserR2dbcAdapter (PERFIL_ACTIVO): si cambia aqui, cambia alli.
     */
    private static final String USUARIO_DEL_CHAT = """
            SELECT u.id, u.first_name, u.timezone, u.language, u.date_format, u.number_format
              FROM finance.users u
             WHERE u.telegram_chat_id = :chatId
               AND u.deleted_at IS NULL
               AND u.is_active
               AND EXISTS (SELECT 1 FROM finance.registration_allowlist a WHERE a.entry = u.phone)
            """;

    /**
     * Abrir el enlace: un solo UPDATE condicionado, sin leer antes. Dos /start del mismo token desde chats distintos
     * los ordena el bloqueo de fila: el segundo vuelve a evaluar el WHERE y no cambia nada (design.md de FIN-206,
     * decision 5). El pedido lo escribe el core con POST /users/me/telegram/link.
     */
    private static final String ABRIR_ENLACE = """
            UPDATE finance.telegram_link_requests r
               SET chat_id = :chatId
              FROM finance.users u
             WHERE u.id = r.user_id
               AND r.token_hash = :tokenHash
               AND r.expires_at > :ahora
               AND (r.chat_id IS NULL OR r.chat_id = :chatId)
               AND u.deleted_at IS NULL
               AND u.is_active
            RETURNING u.id, u.first_name, u.timezone, u.language, u.date_format, u.number_format
            """;

    /**
     * Al abrir un enlace el chat suelta los otros pedidos que tenia abiertos, y manda el ultimo que abrio: un chat
     * tiene a lo sumo uno, sin desempate por vencimiento (design.md de FIN-206, decision 5).
     */
    private static final String SOLTAR_OTROS_PEDIDOS = """
            UPDATE finance.telegram_link_requests
               SET chat_id = NULL
             WHERE chat_id = :chatId
               AND token_hash <> :tokenHash
            """;

    /** El pedido que abrio el chat, con el phone de ahora del usuario y si esta admitido. */
    private static final String PEDIDO_ABIERTO = """
            SELECT u.id, u.first_name, u.timezone, u.language, u.date_format, u.number_format, u.phone,
                   EXISTS (SELECT 1 FROM finance.registration_allowlist a WHERE a.entry = u.phone) AS admitido
              FROM finance.telegram_link_requests r
              JOIN finance.users u ON u.id = r.user_id
             WHERE r.chat_id = :chatId
               AND r.expires_at > :ahora
               AND u.deleted_at IS NULL
               AND u.is_active
            """;

    /**
     * Consume el pedido solo si es de ese usuario, lo abrio ese chat, sigue vigente y el usuario sigue activo, con el
     * mismo phone que leyo pedidoAbierto y todavia admitido: un PATCH entre las dos lecturas lo deja sin consumir.
     */
    private static final String CONSUMIR_PEDIDO = """
            DELETE FROM finance.telegram_link_requests r
             USING finance.users u
             WHERE u.id = r.user_id
               AND r.user_id = :id
               AND r.chat_id = :chatId
               AND r.expires_at > :ahora
               AND u.deleted_at IS NULL
               AND u.is_active
               AND u.phone = :telefono
               AND EXISTS (SELECT 1 FROM finance.registration_allowlist a WHERE a.entry = u.phone)
            """;

    /**
     * Una fila puede seguir con el chat despues de perder el acceso, y ux_users_telegram_chat_id cuenta tambien a los
     * inactivos; y ux_users_phone solo admite un chat guardado por phone (design.md de FIN-206, decisiones 6 y 7).
     * Libera al que tiene este chat y a cualquier otro con el mismo phone y un chat guardado. Devuelve de cada uno el
     * chat que tenia (old.), su idioma y si contaba como vinculado (activo y con el phone admitido): solo ese recibe
     * aviso. Los inactivos tambien se sueltan, porque el indice los cuenta.
     */
    private static final String LIBERAR = """
            UPDATE finance.users u
               SET telegram_chat_id = NULL
             WHERE u.id <> :id
               AND u.deleted_at IS NULL
               AND (u.telegram_chat_id = :chatId
                    OR (u.phone = :telefono AND u.telegram_chat_id IS NOT NULL))
            RETURNING u.id, old.telegram_chat_id AS chat_anterior, u.language,
                      (u.is_active
                       AND EXISTS (SELECT 1 FROM finance.registration_allowlist a WHERE a.entry = u.phone)) AS admitido
            """;

    /** Pisa el chat que el usuario tuviera: solo queda el ultimo que se vinculo. */
    private static final String GUARDAR_CHAT = """
            UPDATE finance.users
               SET telegram_chat_id = :chatId
             WHERE id = :id
            RETURNING id, first_name, timezone, language, date_format, number_format
            """;

    /** Solo si el chat sigue siendo del usuario: no suelta uno que se haya vinculado a otro entretanto. */
    private static final String DESVINCULAR_CHAT = """
            UPDATE finance.users
               SET telegram_chat_id = NULL
             WHERE id = :id
               AND telegram_chat_id = :chatId
            """;

    private final DatabaseClient databaseClient;
    private final TransactionalOperator transaccion;

    public TelegramChatR2dbcAdapter(DatabaseClient databaseClient, ReactiveTransactionManager txManager) {
        this.databaseClient = databaseClient;
        this.transaccion = TransactionalOperator.create(txManager);
    }

    @Override
    public Mono<UsuarioDelBot> usuarioDelChat(long chatId) {
        return databaseClient.sql(USUARIO_DEL_CHAT)
                .bind("chatId", chatId)
                .map((row, metadata) -> usuario(row))
                .one()
                .doOnError(e -> log.warn("No se pudo resolver el chat {}: {}", chatId, e.getClass().getSimpleName()));
    }

    @Override
    public Mono<UsuarioDelBot> abrirEnlace(String token, long chatId, Instant ahora) {
        String hash = Sha256.hex(token);
        Mono<UsuarioDelBot> abierto = databaseClient.sql(ABRIR_ENLACE)
                .bind("chatId", chatId)
                .bind("tokenHash", hash)
                .bind("ahora", instante(ahora))
                .map((row, metadata) -> usuario(row))
                .one()
                .flatMap(usuario -> databaseClient.sql(SOLTAR_OTROS_PEDIDOS)
                        .bind("chatId", chatId)
                        .bind("tokenHash", hash)
                        .fetch()
                        .rowsUpdated()
                        .thenReturn(usuario));

        return transaccion.transactional(abierto)
                .doOnError(e -> log.warn("No se pudo abrir el enlace del chat {}: {}", chatId,
                        e.getClass().getSimpleName()));
    }

    @Override
    public Mono<PedidoDeVinculacion> pedidoAbierto(long chatId, Instant ahora) {
        return databaseClient.sql(PEDIDO_ABIERTO)
                .bind("chatId", chatId)
                .bind("ahora", instante(ahora))
                .map((row, metadata) -> new PedidoDeVinculacion(usuario(row), row.get("phone", String.class),
                        Boolean.TRUE.equals(row.get("admitido", Boolean.class))))
                .first()
                .doOnError(e -> log.warn("No se pudo leer el pedido del chat {}: {}", chatId,
                        e.getClass().getSimpleName()));
    }

    /**
     * Sentencias sueltas y no CTEs que modifican datos: esos UPDATE ven la misma instantanea y su orden no esta
     * garantizado, asi que el indice unico podria saltar al guardar antes de liberar (design.md de FIN-60, decision
     * 3). Sin pedido que consumir no se toca nada: queda vacio y la transaccion no escribe.
     */
    @Override
    public Mono<Vinculacion> vincular(UUID usuario, long chatId, String telefono, Instant ahora) {
        Mono<Vinculacion> vinculacion = databaseClient.sql(CONSUMIR_PEDIDO)
                .bind("id", usuario)
                .bind("chatId", chatId)
                .bind("telefono", telefono)
                .bind("ahora", instante(ahora))
                .fetch()
                .rowsUpdated()
                .filter(filas -> filas > 0)
                .flatMap(consumido -> liberar(usuario, chatId, telefono))
                .flatMap(desvinculados -> databaseClient.sql(GUARDAR_CHAT)
                        .bind("chatId", chatId)
                        .bind("id", usuario)
                        .map((row, metadata) -> usuario(row))
                        .one()
                        .map(vinculado -> new Vinculacion(vinculado, desvinculados)));

        return transaccion.transactional(vinculacion)
                .doOnError(e -> log.warn("No se pudo vincular el chat {}: {}", chatId, e.getClass().getSimpleName()));
    }

    @Override
    public Mono<Void> desvincular(UUID usuario, long chatId) {
        return databaseClient.sql(DESVINCULAR_CHAT)
                .bind("id", usuario)
                .bind("chatId", chatId)
                .fetch()
                .rowsUpdated()
                .doOnError(e -> log.warn("No se pudo desvincular el chat {}: {}", chatId, e.getClass().getSimpleName()))
                .then();
    }

    private Mono<List<Vinculacion.Desvinculado>> liberar(UUID usuario, long chatId, String telefono) {
        return databaseClient.sql(LIBERAR)
                .bind("id", usuario)
                .bind("chatId", chatId)
                .bind("telefono", telefono)
                .map((row, metadata) -> new Liberado(
                        new Vinculacion.Desvinculado(row.get("id", UUID.class),
                                row.get("chat_anterior", Long.class), Locale.of(row.get("language", String.class))),
                        Boolean.TRUE.equals(row.get("admitido", Boolean.class))))
                .all()
                .filter(Liberado::admitido)
                .map(Liberado::desvinculado)
                .collectList();
    }

    private static OffsetDateTime instante(Instant instante) {
        return OffsetDateTime.ofInstant(instante, ZoneOffset.UTC);
    }

    private static UsuarioDelBot usuario(Row row) {
        return new UsuarioDelBot(row.get("id", UUID.class), row.get("first_name", String.class),
                ZoneId.of(row.get("timezone", String.class)), Locale.of(row.get("language", String.class)),
                DateFormat.of(row.get("date_format", String.class)),
                NumberFormat.of(row.get("number_format", String.class)));
    }

    /** Un usuario soltado y si contaba como vinculado: solo esos reciben el aviso. */
    private record Liberado(Vinculacion.Desvinculado desvinculado, boolean admitido) {
    }
}
