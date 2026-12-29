package com.example.backendgigsapp.privacy;

import org.postgresql.util.PSQLException;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.json.JsonMapper;

import javax.sql.DataSource;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Array;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * Prepares the copy of their data that a member asks for by email. It only reads the database, and is run by hand:
 * nothing online gives access to it. See docs/member-data.md.
 * Every column is named here, so that a new one never leaves by accident: MemberDataExportTest fails until someone
 * decides whether it belongs to the copy.
 */
public final class MemberDataExport {

    /** The confirmed address is the only one that proves who the member is, so the copy can only be sent there. */
    public record Export(UUID userId, String email, boolean customer, int gigs, byte[] zip) {
    }

    private static final Path FOLDER = Path.of("build", "member-data");

    private static final String ACCOUNT = """
            select id, login, email, pending_email, created_at,
                   profile_public, profile_show_reviews, profile_show_upcoming, profile_show_support
            from users where id = :userId
            """;

    private static final String PREFERENCES = """
            select language, currency, theme from user_preferences where user_id = :userId
            """;

    private static final String GIGS = """
            select g.id, g.gig_date as date,
                   array(select a.name from gig_artists ga join artists a on a.id = ga.artist_id
                         where ga.gig_id = g.id order by ga.position) as artists,
                   v.name as venue, v.city, v.country, g.price, g.rating, g.review, g.import_id
            from gigs g join venues v on v.id = g.venue_id
            where g.user_id = :userId order by g.gig_date, g.id
            """;

    private static final String IMPORTS = """
            select id, created_at from gig_imports where user_id = :userId order by created_at, id
            """;

    private static final String HOME = """
            select c.name as city, c.region, c.country_code
            from user_homes h join cities c on c.id = h.city_id where h.user_id = :userId
            """;

    private static final String PLACES = """
            select p.city_key as written_city, p.country_key as written_country,
                   c.name as city, c.region, c.country_code
            from user_places p join cities c on c.id = p.city_id
            where p.user_id = :userId order by p.country_key, p.city_key
            """;

    /** As on the website, a member with a private profile is counted but not named. */
    private static final String FOLLOWS = """
            select case when u.profile_public then u.login end as login, f.created_at as since
            from follows f join users u on u.id = f.%s
            where f.%s = :userId order by f.created_at, u.id
            """;

    private static final String SUBSCRIPTION = """
            select customer_id as stripe_customer, confirmed_subscription as stripe_subscription, status, plan,
                   amount as amount_in_cents, currency, started_at, current_period_end, ends_at,
                   reminded_period_end as renewal_announced_for
            from subscriptions where user_id = :userId
            """;

    private final JdbcClient jdbcClient;
    private final TransactionTemplate snapshot;
    private final ObjectWriter json = JsonMapper.builder().build().writerWithDefaultPrettyPrinter();

    MemberDataExport(DataSource dataSource) {
        jdbcClient = JdbcClient.create(dataSource);
        // The database itself refuses any change, and every query sees the same moment.
        snapshot = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        snapshot.setReadOnly(true);
        snapshot.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 1 || !args[0].contains("@")) {
            stop("Give the address that the request came from: --args=\"member@example.com\". See docs/member-data.md.");
        }
        DataSource database = database();
        Optional<Export> found = Optional.empty();
        try {
            found = new MemberDataExport(database).export(args[0]);
        } catch (DataAccessException | TransactionException exception) {
            stop("The database could not be read: " + reason(exception));
        }
        if (found.isEmpty()) {
            stop("No account has confirmed this address. Do not search by login: anyone can know it. "
                    + "What to answer is in docs/member-data.md.");
        }
        Export export = found.orElseThrow();
        Path file = save(export);
        System.out.println("Gigs: " + export.gigs());
        System.out.println("File: " + file.toAbsolutePath());
        System.out.println("Send it to this address only, in a new message: " + export.email());
        if (export.customer()) {
            System.out.println("This member is also a customer in Stripe: see docs/member-data.md for the invoices.");
        }
    }

    /** Finds the account by its confirmed address, never by a login or by an address still to be confirmed. */
    Optional<Export> export(String email) {
        return snapshot.execute(status -> jdbcClient
                .sql("select id from users where lower(email) = lower(:email)")
                .param("email", email.trim()).query(UUID.class).optional()
                .map(this::read));
    }

    private Export read(UUID userId) {
        Map<String, Object> account = rows(ACCOUNT, userId).getFirst();
        Map<String, Object> preferences = first(PREFERENCES, userId);
        List<Map<String, Object>> gigs = rows(GIGS, userId);
        Map<String, Object> subscription = first(SUBSCRIPTION, userId);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("account", account);
        data.put("preferences", preferences);
        data.put("gigs", gigs);
        data.put("imports", rows(IMPORTS, userId));
        data.put("map_home", first(HOME, userId));
        data.put("map_places", rows(PLACES, userId));
        data.put("following", rows(FOLLOWS.formatted("followed_id", "follower_id"), userId));
        data.put("followers", rows(FOLLOWS.formatted("follower_id", "followed_id"), userId));
        data.put("subscription", subscription);

        boolean french = preferences == null || String.valueOf(preferences.get("language")).startsWith("fr");
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("showmory.json", json.writeValueAsBytes(data));
        files.put(french ? "concerts.csv" : "gigs.csv", new GigsCsv(french).write(gigs).getBytes(UTF_8));
        return new Export(userId, (String) account.get("email"), subscription != null, gigs.size(), zip(files));
    }

    private Map<String, Object> first(String sql, UUID userId) {
        return rows(sql, userId).stream().findFirst().orElse(null);
    }

    private List<Map<String, Object>> rows(String sql, UUID userId) {
        List<Map<String, Object>> rows = jdbcClient.sql(sql).param("userId", userId).query().listOfRows();
        rows.forEach(row -> row.replaceAll((column, value) -> plain(value)));
        return rows;
    }

    /** The types of the driver depend on the time zone of the machine, or cannot be written. */
    private static Object plain(Object value) {
        try {
            return switch (value) {
                case Timestamp timestamp -> timestamp.toInstant().toString();
                case Date date -> date.toLocalDate().toString();
                case Array array -> Arrays.asList((Object[]) array.getArray());
                case null, default -> value;
            };
        } catch (SQLException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static byte[] zip(Map<String, byte[]> files) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, UTF_8)) {
            for (Map.Entry<String, byte[]> file : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue());
                zip.closeEntry();
            }
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
        return bytes.toByteArray();
    }

    /** In a folder that Git and Docker ignore. A temporary file can only be read by its owner, and stays so. */
    private static Path save(Export export) throws IOException {
        Files.createDirectories(FOLDER);
        String name = "showmory-%s-%s.zip".formatted(LocalDate.now(ZoneId.of("Europe/Paris")),
                export.userId().toString().substring(0, 8));
        Path temporary = Files.createTempFile(FOLDER, "export", ".tmp");
        try {
            Files.write(temporary, export.zip());
            return Files.move(temporary, FOLDER.resolve(name), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /** The local database of compose.yaml, unless DATABASE_URL names another one. */
    private static DataSource database() {
        String url = System.getenv("DATABASE_URL");
        if (url == null || url.isBlank()) {
            System.out.println("Database: the local one, because DATABASE_URL is empty");
            return new DriverManagerDataSource("jdbc:postgresql://localhost:5435/gigs", "gigs", "gigs");
        }
        String user = System.getenv("DATABASE_USER");
        String password = System.getenv("DATABASE_PASSWORD");
        if (!url.startsWith("jdbc:postgresql://") || user == null || user.isBlank() || password == null || password.isBlank()) {
            stop("DATABASE_URL must start with jdbc:postgresql://, and DATABASE_USER and DATABASE_PASSWORD must be set.");
        }
        System.out.println("Database: " + URI.create(url.substring("jdbc:".length())).getHost());
        return new DriverManagerDataSource(url, user, password);
    }

    /** The message of PostgreSQL, without the address and the settings of the connection. */
    private static String reason(Exception exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof PSQLException) {
                return cause.getMessage();
            }
        }
        return exception.getClass().getSimpleName();
    }

    private static void stop(String message) {
        System.err.println(message);
        System.exit(1);
    }
}
