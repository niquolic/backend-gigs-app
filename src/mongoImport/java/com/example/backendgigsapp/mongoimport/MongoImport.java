package com.example.backendgigsapp.mongoimport;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.flywaydb.core.Flyway;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Copies the users, preferences and gigs of the former MongoDB database to PostgreSQL.
 *
 * MongoDB is only read. Everything is written in one PostgreSQL transaction, read back and compared
 * with the source; any difference cancels the whole copy. Without --commit, the copy is cancelled
 * even when it is correct, which makes it a rehearsal. Logs never contain logins or credentials.
 */
public final class MongoImport {

    // Gig dates were stored as midnight in Paris (Mac) or midnight UTC (Cloud Run). Read in Paris
    // time, both fall on the right day.
    private static final ZoneId GIG_ZONE = ZoneId.of("Europe/Paris");

    record User(UUID id, String login, String passwordHash) {}
    record Preferences(UUID userId, String language, String currency) {}
    record Gig(UUID id, UUID userId, List<String> bands, LocalDate date,
               String venue, String city, String country, BigDecimal price) {}
    record Data(Map<UUID, User> users, Map<UUID, Preferences> preferences, Map<UUID, Gig> gigs) {}

    private MongoImport() {
    }

    public static void main(String[] args) throws SQLException {
        List<String> options = List.of(args);
        Set<String> unknown = new HashSet<>(options);
        unknown.removeAll(Set.of("--commit", "--skip-orphans"));
        if (!unknown.isEmpty()) {
            throw new IllegalArgumentException("Unknown options: " + unknown);
        }
        run(env("MONGODB_URI"), System.getenv().getOrDefault("MONGODB_DATABASE", "GigsAppDB"),
                env("DATABASE_URL"), env("DATABASE_USER"), env("DATABASE_PASSWORD"),
                options.contains("--commit"), options.contains("--skip-orphans"));
    }

    static void run(String mongoUri, String mongoDatabase, String url, String user, String password,
                    boolean commit, boolean skipOrphans) throws SQLException {
        Data source;
        try (MongoClient client = MongoClients.create(mongoUri)) {
            source = read(client.getDatabase(mongoDatabase), skipOrphans);
        }
        if (source.users().isEmpty()) {
            throw new IllegalStateException("No user found in MongoDB: check MONGODB_DATABASE.");
        }

        // Creates the tables if the application has not started on this database yet.
        Flyway.configure().dataSource(url, user, password).load().migrate();

        try (Connection connection = DriverManager.getConnection(url, user, password)) {
            connection.setAutoCommit(false);
            try {
                requireEmptyTarget(connection);
                write(connection, source);
                compare(source, readBack(connection));
                printSummary(source);
                if (commit) {
                    connection.commit();
                    System.out.println("Copy saved. PostgreSQL matches MongoDB.");
                } else {
                    connection.rollback();
                    System.out.println("Rehearsal successful, nothing was saved. Use --commit to save the copy.");
                }
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    private static Data read(MongoDatabase database, boolean skipOrphans) {
        List<String> problems = new ArrayList<>();
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

        Map<UUID, User> users = new LinkedHashMap<>();
        for (Document document : database.getCollection("users").find()) {
            String login = document.getString("login");
            String password = document.getString("password");
            if (login == null || login.isBlank() || password == null || password.isEmpty()) {
                problems.add("user " + document.get("_id") + " has no login or password");
                continue;
            }
            // Very old accounts still have a readable password: it must not be copied as is.
            String hash = password.matches("^\\$2[aby]\\$.{56}$") ? password : encoder.encode(password);
            UUID id = toUuid(document.get("_id"));
            users.put(id, new User(id, login, hash));
        }

        int orphans = 0;
        Map<UUID, Preferences> preferences = new LinkedHashMap<>();
        for (Document document : database.getCollection("user_preferences").find()) {
            UUID userId = toUuidOrNull(document.get("userId"));
            if (!users.containsKey(userId)) {
                orphans++;
                continue;
            }
            preferences.put(userId, new Preferences(userId, document.getString("language"), document.getString("currency")));
        }

        Map<UUID, Gig> gigs = new LinkedHashMap<>();
        for (Document document : database.getCollection("gigs").find()) {
            UUID userId = toUuidOrNull(document.get("userId"));
            if (!users.containsKey(userId)) {
                orphans++;
                continue;
            }
            try {
                Gig gig = toGig(document, userId);
                gigs.put(gig.id(), gig);
            } catch (RuntimeException exception) {
                problems.add("gig " + document.get("_id") + ": " + exception.getMessage());
            }
        }

        if (orphans > 0) {
            System.out.println(orphans + " gigs or preferences belong to a user that no longer exists.");
            if (!skipOrphans) {
                problems.add(orphans + " documents without user; use --skip-orphans to leave them out");
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Nothing was copied:\n- " + String.join("\n- ", problems));
        }
        return new Data(users, preferences, gigs);
    }

    private static Gig toGig(Document document, UUID userId) {
        List<String> bands = document.getList("bands", String.class);
        if (bands == null || bands.isEmpty() || bands.contains(null)) {
            throw new IllegalArgumentException("no band");
        }
        if (!(document.get("date") instanceof Date date)) {
            throw new IllegalArgumentException("no valid date");
        }
        return new Gig(toUuid(document.get("_id")), userId, List.copyOf(bands),
                date.toInstant().atZone(GIG_ZONE).toLocalDate(),
                blankToNull(document.getString("venue")), blankToNull(document.getString("city")),
                blankToNull(document.getString("country")), toPrice(document.get("price")));
    }

    private static BigDecimal toPrice(Object price) {
        return price == null || price.toString().isBlank()
                ? null
                : new BigDecimal(price.toString().trim()).setScale(2, RoundingMode.HALF_UP);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    /** The 24 hexadecimal digits of the MongoDB ID, after 8 zeros: the same document always gets the same UUID. */
    static UUID toUuid(Object mongoId) {
        String hex = "00000000" + new ObjectId(mongoId.toString()).toHexString();
        return UUID.fromString(hex.replaceFirst("(.{8})(.{4})(.{4})(.{4})(.{12})", "$1-$2-$3-$4-$5"));
    }

    private static UUID toUuidOrNull(Object mongoId) {
        return mongoId != null && ObjectId.isValid(mongoId.toString()) ? toUuid(mongoId) : null;
    }

    private static void requireEmptyTarget(Connection connection) throws SQLException {
        try (ResultSet result = connection.createStatement().executeQuery("select count(*) from users")) {
            result.next();
            if (result.getLong(1) > 0) {
                throw new IllegalStateException("The PostgreSQL database already contains users: nothing was copied.");
            }
        }
    }

    private static void write(Connection connection, Data data) throws SQLException {
        batch(connection, "insert into users (id, login, password_hash) values (?, ?, ?)",
                data.users().values().stream().map(user -> row(user.id(), user.login(), user.passwordHash())).toList());
        batch(connection, "insert into user_preferences (user_id, language, currency) values (?, ?, ?)",
                data.preferences().values().stream().map(p -> row(p.userId(), p.language(), p.currency())).toList());
        batch(connection, "insert into artists (name) values (?)",
                data.gigs().values().stream().flatMap(gig -> gig.bands().stream()).distinct().map(MongoImport::row).toList());
        batch(connection, "insert into venues (name, city, country) values (?, ?, ?) on conflict do nothing",
                data.gigs().values().stream().map(gig -> row(gig.venue(), gig.city(), gig.country())).toList());
        batch(connection, """
                        insert into gigs (id, user_id, venue_id, gig_date, price)
                        select ?, ?, id, ?, ? from venues
                        where name is not distinct from ? and city is not distinct from ? and country is not distinct from ?
                        """,
                data.gigs().values().stream().map(gig -> row(gig.id(), gig.userId(), gig.date(), gig.price(),
                        gig.venue(), gig.city(), gig.country())).toList());
        List<Object[]> gigArtists = new ArrayList<>();
        for (Gig gig : data.gigs().values()) {
            for (int position = 0; position < gig.bands().size(); position++) {
                gigArtists.add(row(gig.id(), position, gig.bands().get(position)));
            }
        }
        batch(connection, "insert into gig_artists (gig_id, position, artist_id) select ?, ?, id from artists where name = ?", gigArtists);
    }

    private static Object[] row(Object... values) {
        return values;
    }

    private static void batch(Connection connection, String sql, List<Object[]> rows) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (Object[] row : rows) {
                for (int i = 0; i < row.length; i++) {
                    statement.setObject(i + 1, row[i]);
                }
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private static Data readBack(Connection connection) throws SQLException {
        Map<UUID, User> users = new LinkedHashMap<>();
        Map<UUID, Preferences> preferences = new LinkedHashMap<>();
        Map<UUID, Gig> gigs = new LinkedHashMap<>();
        try (ResultSet result = connection.createStatement().executeQuery("select id, login, password_hash from users")) {
            while (result.next()) {
                UUID id = result.getObject(1, UUID.class);
                users.put(id, new User(id, result.getString(2), result.getString(3)));
            }
        }
        try (ResultSet result = connection.createStatement().executeQuery("select user_id, language, currency from user_preferences")) {
            while (result.next()) {
                UUID id = result.getObject(1, UUID.class);
                preferences.put(id, new Preferences(id, result.getString(2), result.getString(3)));
            }
        }
        try (ResultSet result = connection.createStatement().executeQuery("""
                select g.id, g.user_id, array_agg(a.name order by ga.position), g.gig_date, v.name, v.city, v.country, g.price
                from gigs g
                join venues v on v.id = g.venue_id
                join gig_artists ga on ga.gig_id = g.id
                join artists a on a.id = ga.artist_id
                group by g.id, v.id
                """)) {
            while (result.next()) {
                UUID id = result.getObject(1, UUID.class);
                gigs.put(id, new Gig(id, result.getObject(2, UUID.class),
                        List.of((String[]) result.getArray(3).getArray()), result.getObject(4, LocalDate.class),
                        result.getString(5), result.getString(6), result.getString(7), result.getBigDecimal(8)));
            }
        }
        return new Data(users, preferences, gigs);
    }

    private static void compare(Data expected, Data actual) {
        // Records compare every field, including the order of the bands.
        if (!expected.users().equals(actual.users()) || !expected.preferences().equals(actual.preferences())
                || !expected.gigs().equals(actual.gigs())) {
            throw new IllegalStateException("PostgreSQL does not match MongoDB: the copy was cancelled.");
        }
    }

    /** Figures to compare with the statistics page. Accounts are shown by ID, never by login. */
    private static void printSummary(Data data) {
        System.out.printf("%d users, %d preferences, %d gigs%n",
                data.users().size(), data.preferences().size(), data.gigs().size());
        for (UUID userId : data.users().keySet()) {
            List<Gig> gigs = data.gigs().values().stream().filter(gig -> gig.userId().equals(userId)).toList();
            Map<Integer, Integer> years = new TreeMap<>();
            gigs.forEach(gig -> years.merge(gig.date().getYear(), 1, Integer::sum));
            BigDecimal total = gigs.stream().map(Gig::price).filter(price -> price != null)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            System.out.printf("- %s: %d gigs, %d different bands, total price %s, by year %s%n", userId, gigs.size(),
                    gigs.stream().flatMap(gig -> gig.bands().stream()).distinct().count(), total, years);
        }
    }

    private static String env(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing environment variable: " + name);
        }
        return value;
    }
}
