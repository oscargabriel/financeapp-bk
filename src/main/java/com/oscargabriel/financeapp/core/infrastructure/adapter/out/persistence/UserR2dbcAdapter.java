package com.oscargabriel.financeapp.core.infrastructure.adapter.out.persistence;

import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.ReactiveTransactionManager;
import org.springframework.transaction.reactive.TransactionalOperator;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.core.domain.model.Language;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.core.domain.model.ProfileChanges;
import com.oscargabriel.financeapp.core.domain.model.SavedProfile;
import com.oscargabriel.financeapp.core.domain.model.User;
import com.oscargabriel.financeapp.core.domain.model.UserCredentials;
import com.oscargabriel.financeapp.core.domain.model.UserProfile;
import com.oscargabriel.financeapp.core.domain.port.out.UserRepositoryPort;

import io.r2dbc.spi.Row;
import reactor.core.publisher.Mono;

@Component
public class UserR2dbcAdapter implements UserRepositoryPort {

    /** Nombre del unico de phone en docs/database/schema.sql: renombrarlo alli manda el 409 a email. */
    private static final String INDICE_CELULAR = "ux_users_phone";

    /**
     * El renombre de las de respaldo choca con este unico solo si otra peticion crea la categoria entre
     * el NOT EXISTS y el UPDATE: reintentar el parche la ve y conserva el nombre.
     */
    private static final String INDICE_NOMBRE_CATEGORIA = "ux_categories_user_name";

    private static final String EXISTE_EMAIL = """
            SELECT EXISTS (
                SELECT 1
                  FROM finance.users
                 WHERE lower(email) = lower(:email)
                   AND deleted_at IS NULL
            )
            """;

    /**
     * is_active y deleted_at se filtran aqui, no en el caso de uso: asi no hay forma de emitir un
     * token para una cuenta desactivada por haberse olvidado una condicion aguas arriba.
     */
    private static final String CREDENCIALES_ACTIVAS = """
            SELECT id, password_hash, token_version, google_sub
              FROM finance.users
             WHERE lower(email) = lower(:email)
               AND deleted_at IS NULL
               AND is_active
            """;

    /** Mismo filtro que CREDENCIALES_ACTIVAS, por la cuenta Google vinculada (FIN-52). */
    private static final String CREDENCIALES_GOOGLE_ACTIVAS = """
            SELECT id, password_hash, token_version, google_sub
              FROM finance.users
             WHERE google_sub = :googleSub
               AND deleted_at IS NULL
               AND is_active
            """;

    /** Mismo criterio que ux_users_google_sub: solo entre los no borrados. */
    private static final String EXISTE_GOOGLE = """
            SELECT EXISTS (
                SELECT 1
                  FROM finance.users
                 WHERE google_sub = :googleSub
                   AND deleted_at IS NULL
            )
            """;

    /**
     * google_sub IS NULL en el WHERE: si otra peticion vinculo entre la lectura y este UPDATE, no lo
     * pisa y no actualiza ninguna fila.
     */
    private static final String VINCULAR_GOOGLE = """
            UPDATE finance.users
               SET google_sub = :googleSub
             WHERE id = :id
               AND google_sub IS NULL
               AND deleted_at IS NULL
               AND is_active
            """;

    /**
     * Mismo filtro que CREDENCIALES_ACTIVAS: un token vigente de un usuario desactivado no ve su perfil.
     * Los metodos de entrada salen como booleanos: el hash y el sub no salen de la base (FIN-53).
     * telegram_linked es el chat guardado con el phone admitido (FIN-60): la misma regla que copia
     * TelegramChatR2dbcAdapter para el bot; si cambia aqui, cambia alli.
     */
    private static final String PERFIL_ACTIVO = """
            SELECT id, email, first_name, last_name, phone, base_currency_code, timezone, language,
                   date_format, number_format,
                   password_hash IS NOT NULL AS has_password, google_sub IS NOT NULL AS google_linked,
                   telegram_chat_id IS NOT NULL
                       AND EXISTS (SELECT 1 FROM finance.registration_allowlist a WHERE a.entry = phone)
                       AS telegram_linked
              FROM finance.users
             WHERE id = :id
               AND deleted_at IS NULL
               AND is_active
            """;

    /** Mismo filtro que CREDENCIALES_ACTIVAS, por id. password_hash nulo si se registro con Google. */
    private static final String CREDENCIALES_POR_ID = """
            SELECT id, password_hash, token_version, google_sub
              FROM finance.users
             WHERE id = :id
               AND deleted_at IS NULL
               AND is_active
            """;

    /** Mismo criterio que ux_users_email: sin distinguir mayusculas y solo entre los no borrados. */
    private static final String EXISTE_EMAIL_DE_OTRO = """
            SELECT EXISTS (
                SELECT 1
                  FROM finance.users
                 WHERE lower(email) = lower(:email)
                   AND deleted_at IS NULL
                   AND id <> :id
            )
            """;

    /**
     * Las columnas del perfil guardado, como PERFIL_ACTIVO, y el chat que la sentencia desvinculo si
     * estaba vinculado (FIN-148): old. es la fila de antes del UPDATE, desde PostgreSQL 18. Un chat
     * guardado con un phone sin admitir ya contaba como sin vincular, y no sale.
     */
    private static final String PERFIL_GUARDADO = """
            RETURNING id, email, first_name, last_name, phone, base_currency_code, timezone, language,
                      date_format, number_format,
                      password_hash IS NOT NULL AS has_password, google_sub IS NOT NULL AS google_linked,
                      telegram_chat_id IS NOT NULL
                          AND EXISTS (SELECT 1 FROM finance.registration_allowlist a WHERE a.entry = phone)
                          AS telegram_linked,
                      CASE WHEN new.telegram_chat_id IS NULL
                            AND old.telegram_chat_id IS NOT NULL
                            AND EXISTS (SELECT 1 FROM finance.registration_allowlist a WHERE a.entry = old.phone)
                           THEN old.telegram_chat_id END AS unlinked_chat_id
            """;

    /**
     * Cada columna se asigna solo si el parche la cambia (FIN-240): COALESCE para las que no admiten NULL,
     * y el booleano para last_name y phone, donde NULL es borrar. PostgreSQL evalua el SET sobre la version
     * mas reciente de la fila, asi que dos parches solapados con campos distintos no se pisan.
     * updated_at lo pone trg_users_updated_at. Un phone distinto desvincula el chat, que se verifico con el
     * anterior (FIN-60): en el SET, phone es todavia el guardado.
     */
    private static final String ACTUALIZAR_PERFIL = """
            UPDATE finance.users
               SET email = COALESCE(:email, email),
                   first_name = COALESCE(:firstName, first_name),
                   last_name = CASE WHEN :lastNameChanged THEN :lastName ELSE last_name END,
                   phone = CASE WHEN :phoneChanged THEN :phone ELSE phone END,
                   telegram_chat_id = CASE WHEN :phoneChanged AND phone IS DISTINCT FROM :phone THEN NULL ELSE telegram_chat_id END,
                   base_currency_code = COALESCE(:baseCurrencyCode, base_currency_code),
                   timezone = COALESCE(:timezone, timezone),
                   language = COALESCE(:language, language),
                   date_format = COALESCE(:dateFormat, date_format),
                   number_format = COALESCE(:numberFormat, number_format)
             WHERE id = :id
               AND deleted_at IS NULL
               AND is_active
            """ + PERFIL_GUARDADO;

    /**
     * Corre aunque no haya chat que limpiar, y trg_users_updated_at mueve updated_at: se acepta para no
     * consultar antes (design.md de FIN-148, decision 3). La lista de admitidos no se toca.
     */
    private static final String DESVINCULAR_TELEGRAM = """
            UPDATE finance.users
               SET telegram_chat_id = NULL,
                   phone = CASE WHEN :removePhone THEN NULL ELSE phone END
             WHERE id = :id
               AND deleted_at IS NULL
               AND is_active
            """ + PERFIL_GUARDADO;

    /**
     * Sube token_version en la misma sentencia (FIN-47): todo access y todo refresh emitido con la
     * version anterior deja de servir en el acto, sin tocar refresh_tokens.
     */
    private static final String ACTUALIZAR_CLAVE = """
            UPDATE finance.users
               SET password_hash = :passwordHash,
                   token_version = token_version + 1
             WHERE id = :id
               AND deleted_at IS NULL
               AND is_active
            """;

    /**
     * Como ACTUALIZAR_CLAVE, pero solo si no tiene contrasena y la cuenta Google es la suya: dos
     * definiciones simultaneas no se pisan, y la segunda no actualiza ninguna fila (FIN-53).
     */
    private static final String DEFINIR_PRIMERA_CLAVE = """
            UPDATE finance.users
               SET password_hash = :passwordHash,
                   token_version = token_version + 1
             WHERE id = :id
               AND password_hash IS NULL
               AND google_sub = :googleSub
               AND deleted_at IS NULL
               AND is_active
            """;

    private static final String INSERTAR_USUARIO = """
            INSERT INTO finance.users
                   (id, email, password_hash, first_name, last_name, phone, base_currency_code, timezone,
                    language, date_format, number_format, google_sub)
            VALUES (:id, :email, :passwordHash, :firstName, :lastName, :phone, :baseCurrencyCode, :timezone,
                    :language, :dateFormat, :numberFormat, :googleSub)
            """;

    /**
     * uuidv7() es nativo desde PostgreSQL 18: copiar las categorias en una sola sentencia conserva
     * el mismo tipo de identificador que genera la aplicacion, sin traerse la semilla a memoria
     * para insertarla fila por fila.
     */
    private static final String COPIAR_CATEGORIAS = """
            INSERT INTO finance.categories
                   (id, user_id, name, applies_to, icon, color, sort_order, is_system, is_fallback)
            SELECT uuidv7(), :userId, d.name, d.applies_to, d.icon, d.color, d.sort_order, TRUE, d.is_fallback
              FROM finance.default_categories d
             WHERE d.is_active
               AND d.language = :language
            """;

    /**
     * Cada respaldo vivo toma el nombre de la de su tipo en la semilla del idioma nuevo, salvo la que
     * choque con otra categoria viva del usuario: el choque se evita aqui y no capturando la violacion de
     * ux_categories_user_name, que aborta la transaccion y con ella el cambio de idioma (FIN-188).
     */
    private static final String RENOMBRAR_RESPALDO = """
            UPDATE finance.categories c
               SET name = d.name
              FROM finance.default_categories d
             WHERE c.user_id = :userId AND c.is_fallback AND c.deleted_at IS NULL
               AND d.is_fallback AND d.is_active AND d.language = :language AND d.applies_to = c.applies_to
               AND NOT EXISTS (SELECT 1 FROM finance.categories o
                                WHERE o.user_id = c.user_id AND o.deleted_at IS NULL AND o.id <> c.id
                                  AND lower(o.name) = lower(d.name))
            """;

    private final DatabaseClient databaseClient;
    private final TransactionalOperator transaccion;

    public UserR2dbcAdapter(DatabaseClient databaseClient, ReactiveTransactionManager txManager) {
        this.databaseClient = databaseClient;
        this.transaccion = TransactionalOperator.create(txManager);
    }

    @Override
    public Mono<Boolean> existsByEmail(String email) {
        return databaseClient.sql(EXISTE_EMAIL)
                .bind("email", email)
                .map((row, metadata) -> row.get(0, Boolean.class))
                .one();
    }

    @Override
    public Mono<UserCredentials> findActiveByEmail(String email) {
        return databaseClient.sql(CREDENCIALES_ACTIVAS)
                .bind("email", email)
                .map((row, metadata) -> credenciales(row))
                .one();
    }

    @Override
    public Mono<UserCredentials> findActiveByGoogleSub(String googleSub) {
        return databaseClient.sql(CREDENCIALES_GOOGLE_ACTIVAS)
                .bind("googleSub", googleSub)
                .map((row, metadata) -> credenciales(row))
                .one();
    }

    @Override
    public Mono<Boolean> existsByGoogleSub(String googleSub) {
        return databaseClient.sql(EXISTE_GOOGLE)
                .bind("googleSub", googleSub)
                .map((row, metadata) -> row.get(0, Boolean.class))
                .one();
    }

    /**
     * Un sub que otro usuario tomo entre la busqueda y el UPDATE choca con ux_users_google_sub: para
     * el caso de uso es lo mismo que no haber podido vincular.
     */
    @Override
    public Mono<Boolean> linkGoogle(UUID id, String googleSub) {
        return databaseClient.sql(VINCULAR_GOOGLE)
                .bind("id", id)
                .bind("googleSub", googleSub)
                .fetch()
                .rowsUpdated()
                .map(filas -> filas > 0)
                .onErrorResume(DataIntegrityViolationException.class, e -> Mono.just(false));
    }

    private static UserCredentials credenciales(Row row) {
        return new UserCredentials(
                row.get("id", UUID.class),
                row.get("password_hash", String.class),
                row.get("token_version", Integer.class),
                row.get("google_sub", String.class));
    }

    @Override
    public Mono<UserProfile> findActiveProfile(UUID id) {
        return databaseClient.sql(PERFIL_ACTIVO)
                .bind("id", id)
                .map((row, metadata) -> perfil(row))
                .one();
    }

    @Override
    public Mono<UserCredentials> findActiveCredentials(UUID id) {
        return databaseClient.sql(CREDENCIALES_POR_ID)
                .bind("id", id)
                .map((row, metadata) -> credenciales(row))
                .one();
    }

    @Override
    public Mono<Boolean> existsByEmailForOtherUser(String email, UUID id) {
        return databaseClient.sql(EXISTE_EMAIL_DE_OTRO)
                .bind("email", email)
                .bind("id", id)
                .map((row, metadata) -> row.get(0, Boolean.class))
                .one();
    }

    @Override
    public Mono<SavedProfile> updateProfile(UUID id, ProfileChanges changes) {
        DatabaseClient.GenericExecuteSpec sentencia = databaseClient.sql(ACTUALIZAR_PERFIL)
                .bind("id", id)
                .bind("lastNameChanged", changes.lastNameChanged())
                .bind("phoneChanged", changes.phoneChanged());
        sentencia = bindOpcional(sentencia, "email", changes.email());
        sentencia = bindOpcional(sentencia, "firstName", changes.firstName());
        sentencia = bindOpcional(sentencia, "lastName", changes.lastName());
        sentencia = bindOpcional(sentencia, "phone", changes.phone());
        sentencia = bindOpcional(sentencia, "baseCurrencyCode", changes.baseCurrencyCode());
        sentencia = bindOpcional(sentencia, "timezone", changes.timezone());
        sentencia = bindOpcional(sentencia, "language", changes.language() == null ? null : changes.language().code());
        sentencia = bindOpcional(sentencia, "dateFormat", changes.dateFormat() == null ? null : changes.dateFormat().code());
        sentencia = bindOpcional(sentencia, "numberFormat", changes.numberFormat() == null ? null : changes.numberFormat().code());

        Mono<SavedProfile> guardar = sentencia.map((row, metadata) -> guardado(row)).one();
        if (changes.language() != null) {
            guardar = guardar.flatMap(guardado -> renombrarRespaldo(id, changes.language()).thenReturn(guardado))
                    .as(transaccion::transactional);
        }
        return guardar
                .onErrorMap(DataIntegrityViolationException.class, this::comoConflicto);
    }

    private Mono<Long> renombrarRespaldo(UUID id, Language language) {
        return databaseClient.sql(RENOMBRAR_RESPALDO)
                .bind("userId", id)
                .bind("language", language.code())
                .fetch()
                .rowsUpdated();
    }

    @Override
    public Mono<SavedProfile> unlinkTelegram(UUID id, boolean removePhone) {
        return databaseClient.sql(DESVINCULAR_TELEGRAM)
                .bind("id", id)
                .bind("removePhone", removePhone)
                .map((row, metadata) -> guardado(row))
                .one();
    }

    @Override
    public Mono<Void> updatePassword(UUID id, String passwordHash) {
        return databaseClient.sql(ACTUALIZAR_CLAVE)
                .bind("id", id)
                .bind("passwordHash", passwordHash)
                .fetch()
                .rowsUpdated()
                .then();
    }

    @Override
    public Mono<Boolean> setFirstPassword(UUID id, String googleSub, String passwordHash) {
        return databaseClient.sql(DEFINIR_PRIMERA_CLAVE)
                .bind("id", id)
                .bind("googleSub", googleSub)
                .bind("passwordHash", passwordHash)
                .fetch()
                .rowsUpdated()
                .map(filas -> filas == 1);
    }

    private static UserProfile perfil(Row row) {
        return new UserProfile(
                row.get("id", UUID.class),
                row.get("email", String.class),
                row.get("first_name", String.class),
                row.get("last_name", String.class),
                row.get("phone", String.class),
                row.get("base_currency_code", String.class),
                row.get("timezone", String.class),
                Language.of(row.get("language", String.class)),
                DateFormat.of(row.get("date_format", String.class)),
                NumberFormat.of(row.get("number_format", String.class)),
                row.get("has_password", Boolean.class),
                row.get("google_linked", Boolean.class),
                row.get("telegram_linked", Boolean.class));
    }

    private static SavedProfile guardado(Row row) {
        return new SavedProfile(perfil(row), row.get("unlinked_chat_id", Long.class));
    }

    @Override
    public Mono<Long> createWithDefaultCategories(User user) {
        return insertarUsuario(user)
                .then(copiarCategorias(user))
                .as(transaccion::transactional)
                .onErrorMap(DataIntegrityViolationException.class, this::comoConflicto);
    }

    private Mono<Long> insertarUsuario(User user) {
        DatabaseClient.GenericExecuteSpec sentencia = databaseClient.sql(INSERTAR_USUARIO)
                .bind("id", user.id())
                .bind("email", user.email())
                .bind("firstName", user.firstName())
                .bind("baseCurrencyCode", user.baseCurrencyCode())
                .bind("timezone", user.timezone())
                .bind("language", user.language().code())
                .bind("dateFormat", user.dateFormat().code())
                .bind("numberFormat", user.numberFormat().code());

        sentencia = bindOpcional(sentencia, "passwordHash", user.passwordHash());
        sentencia = bindOpcional(sentencia, "lastName", user.lastName());
        sentencia = bindOpcional(sentencia, "phone", user.phone());
        sentencia = bindOpcional(sentencia, "googleSub", user.googleSub());

        return sentencia.fetch().rowsUpdated();
    }

    /** bind no admite null: un opcional ausente va con bindNull y su tipo. */
    private static DatabaseClient.GenericExecuteSpec bindOpcional(
            DatabaseClient.GenericExecuteSpec sentencia, String nombre, String valor) {
        return valor == null ? sentencia.bindNull(nombre, String.class) : sentencia.bind(nombre, valor);
    }

    private Mono<Long> copiarCategorias(User user) {
        return databaseClient.sql(COPIAR_CATEGORIAS)
                .bind("userId", user.id())
                .bind("language", user.language().code())
                .fetch()
                .rowsUpdated();
    }

    /**
     * Traduce al 409 la violacion de un unico de users en el INSERT del alta o el UPDATE del perfil.
     * El celular siempre llega por aqui: nadie pregunta antes si esta libre, y ux_users_phone es el que
     * responde (FIN-147). El correo solo en la carrera: el caso de uso ya pregunto, pero entre esa
     * consulta y la escritura cabe otro registro, y ux_users_email lo corta. Se reconoce el indice por
     * su nombre en el mensaje, nunca por el valor, que va en el detalle de PostgreSQL.
     */
    private DomainException comoConflicto(DataIntegrityViolationException e) {
        if (e.getMessage() != null && e.getMessage().contains(INDICE_CELULAR)) {
            return new DomainException(ErrorCategory.CONFLICT, ErrorCodes.DUPLICATE_RESOURCE,
                    "error.usuario.celular-registrado", "phone", e);
        }
        if (e.getMessage() != null && e.getMessage().contains(INDICE_NOMBRE_CATEGORIA)) {
            return new DomainException(ErrorCategory.CONFLICT, ErrorCodes.DUPLICATE_RESOURCE,
                    "error.usuario.categoria-cambio-con-idioma", "language", e);
        }
        return new DomainException(ErrorCategory.CONFLICT, ErrorCodes.DUPLICATE_RESOURCE,
                "error.alta.correo-registrado", "email", e);
    }
}
