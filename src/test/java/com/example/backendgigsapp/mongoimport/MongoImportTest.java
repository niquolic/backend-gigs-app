package com.example.backendgigsapp.mongoimport;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MongoImportTest {

    private static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7.0");
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");
    private static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder();

    private static MongoClient client;

    private final ObjectId userId = new ObjectId();
    private final String hash = ENCODER.encode("correct-horse-123");
    private MongoDatabase mongo;

    @BeforeAll
    static void start() {
        MONGO.start();
        POSTGRES.start();
        client = MongoClients.create(MONGO.getConnectionString());
    }

    @AfterAll
    static void stop() {
        client.close();
        MONGO.stop();
        POSTGRES.stop();
    }

    @BeforeEach
    void fillMongo() throws SQLException {
        execute("drop schema public cascade; create schema public");
        mongo = client.getDatabase("source");
        mongo.drop();
        ObjectId oldUser = new ObjectId();
        mongo.getCollection("users").insertMany(List.of(
                new Document("_id", userId).append("login", "current").append("password", hash),
                new Document("_id", oldUser).append("login", "old").append("password", "readable-password")));
        mongo.getCollection("user_preferences").insertOne(
                new Document("userId", userId).append("language", "fr").append("currency", "EUR"));
        mongo.getCollection("gigs").insertMany(List.of(
                gig(userId, "2025-12-31T23:00:00Z", 45.5, "Muse", "Architects"),
                gig(userId, "2026-01-01T00:00:00Z", 30, "Muse"),
                gig(userId, "2019-06-15T22:00:00Z", "12.30", "Gojira", "Gojira"),
                gig(oldUser, "2018-03-01T23:00:00Z", null, "Muse").append("venue", null).append("country", "")));
    }

    @Test
    void copiesEverythingWithoutChangingMongo() throws SQLException {
        List<Document> before = mongo.getCollection("users").find().into(new java.util.ArrayList<>());

        run(true, false);

        assertEquals("2", query("select count(*) from users"));
        assertEquals("4", query("select count(*) from gigs"));
        assertEquals("fr/EUR", query("select language || '/' || currency from user_preferences"));
        assertEquals("2", query("select count(*) from gigs where gig_date = '2026-01-01'"));
        assertEquals("1", query("select count(*) from gigs where gig_date = '2019-06-16'"));
        assertEquals("87.80", query("select sum(price) from gigs"));
        assertEquals("Muse,Architects", query("""
                select string_agg(a.name, ',' order by ga.position) from gig_artists ga
                join artists a on a.id = ga.artist_id join gigs g on g.id = ga.gig_id where g.price = 45.5"""));
        assertEquals("1", query("select count(*) from venues where name is null and country is null and city = 'Lille'"));
        assertEquals(hash, query("select password_hash from users where login = 'current'"));
        assertTrue(ENCODER.matches("readable-password", query("select password_hash from users where login = 'old'")));
        assertEquals(before, mongo.getCollection("users").find().into(new java.util.ArrayList<>()));
    }

    @Test
    void aRehearsalSavesNothing() throws SQLException {
        run(false, false);
        assertEquals("0", query("select count(*) from users"));
    }

    @Test
    void refusesADatabaseThatAlreadyHasUsers() throws SQLException {
        run(true, false);
        assertThrows(IllegalStateException.class, () -> run(true, false));
        assertEquals("4", query("select count(*) from gigs"));
    }

    @Test
    void gigsWithoutUserAreOnlyLeftOutOnRequest() throws SQLException {
        mongo.getCollection("gigs").insertOne(gig(new ObjectId(), "2020-01-01T00:00:00Z", 10, "Korn"));

        assertThrows(IllegalStateException.class, () -> run(true, false));
        run(true, true);
        assertEquals("4", query("select count(*) from gigs"));
    }

    @Test
    void anInvalidGigCancelsTheCopy() {
        mongo.getCollection("gigs").insertOne(new Document("userId", userId.toHexString()).append("bands", List.of("Korn")));

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> run(true, false));
        assertTrue(error.getMessage().contains("no valid date"), error.getMessage());
    }

    private void run(boolean commit, boolean skipOrphans) throws SQLException {
        MongoImport.run(MONGO.getConnectionString(), "source", POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword(), commit, skipOrphans);
    }

    private Document gig(ObjectId owner, String date, Object price, String... bands) {
        return new Document("userId", owner.toHexString()).append("bands", List.of(bands))
                .append("date", Date.from(Instant.parse(date))).append("price", price)
                .append("venue", "Zenith").append("city", "Lille").append("country", "France");
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private void execute(String sql) throws SQLException {
        try (Connection connection = connect()) {
            connection.createStatement().execute(sql);
        }
    }

    private String query(String sql) throws SQLException {
        try (Connection connection = connect(); ResultSet result = connection.createStatement().executeQuery(sql)) {
            result.next();
            return result.getString(1);
        }
    }
}
