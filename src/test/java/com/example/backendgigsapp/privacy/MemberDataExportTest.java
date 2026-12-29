package com.example.backendgigsapp.privacy;

import com.example.backendgigsapp.AbstractPostgresIntegrationTest;
import com.example.backendgigsapp.privacy.MemberDataExport.Export;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import javax.sql.DataSource;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class MemberDataExportTest extends AbstractPostgresIntegrationTest {

    /**
     * Everything the database keeps about a member. After adding a table or a column, decide whether
     * MemberDataExport gives it, say it in docs/member-data.md, then add it here.
     */
    private static final Map<String, String> KNOWN_COLUMNS = new TreeMap<>(Map.ofEntries(
            // Left out: password_hash is a secret, session_version is a counter.
            Map.entry("users", "created_at, email, id, login, password_hash, pending_email, profile_public, "
                    + "profile_show_reviews, profile_show_support, profile_show_upcoming, session_version"),
            Map.entry("user_preferences", "currency, language, theme, user_id"),
            Map.entry("gigs", "gig_date, id, import_id, price, rating, review, user_id, venue_id"),
            Map.entry("gig_artists", "artist_id, gig_id, position"),
            Map.entry("gig_imports", "created_at, id, user_id"),
            Map.entry("user_homes", "city_id, user_id"),
            Map.entry("user_places", "city_id, city_key, country_key, user_id"),
            Map.entry("follows", "created_at, followed_id, follower_id"),
            // Left out: synced_at is the time of a technical copy.
            Map.entry("subscriptions", "amount, confirmed_subscription, currency, current_period_end, customer_id, "
                    + "ends_at, plan, reminded_period_end, started_at, status, synced_at, user_id"),
            // Left out: short-lived security data.
            Map.entry("account_tokens", "email, expires_at, purpose, token_hash, user_id"),
            Map.entry("revoked_tokens", "expires_at, token_hash, user_id")));

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcClient jdbcClient;

    private final String key = UUID.randomUUID().toString().substring(0, 8);
    private MemberDataExport tool;

    @BeforeEach
    void prepare() {
        tool = new MemberDataExport(dataSource);
    }

    @Test
    void givesEverythingTheMemberHas() throws IOException {
        UUID member = member("marie", true);
        UUID visible = member("visible", true);
        UUID hidden = member("hidden", false);
        gig(member, "2024-05-18", "Zénith", "45.50", "4.5", "Très bien ; \"vraiment\"", "-M-", "Tyler, The Creator");
        insert("insert into user_preferences (user_id, language, currency) values (?, 'fr', 'EUR')", member);
        insert("insert into gig_imports (user_id, id) values (?, ?)", member, UUID.randomUUID());
        int city = jdbcClient.sql("select min(id) from cities").query(Integer.class).single();
        insert("insert into user_homes (user_id, city_id) values (?, ?)", member, city);
        insert("insert into user_places (user_id, city_key, country_key, city_id) values (?, 'lille', 'france', ?)", member, city);
        insert("insert into follows (follower_id, followed_id) values (?, ?)", member, visible);
        insert("insert into follows (follower_id, followed_id) values (?, ?)", member, hidden);
        insert("insert into follows (follower_id, followed_id) values (?, ?)", hidden, member);
        insert("insert into subscriptions (user_id, customer_id, status, plan, amount) values (?, ?, 'active', 'YEARLY', 1199)",
                member, "cus_" + key);

        Export export = tool.export(address("MARIE")).orElseThrow();
        Map<String, String> files = unzip(export);
        JsonNode data = JsonMapper.shared().readTree(files.get("showmory.json"));

        assertEquals(address("marie"), export.email());
        assertTrue(export.customer());
        assertEquals("marie-" + key, data.at("/account/login").asString());
        assertEquals("EUR", data.at("/preferences/currency").asString());
        assertEquals("2024-05-18", data.at("/gigs/0/date").asString());
        assertEquals("[\"-M-\",\"Tyler, The Creator\"]", data.at("/gigs/0/artists").toString());
        assertEquals(1, data.get("imports").size());
        assertFalse(data.at("/map_home/city").asString().isBlank());
        assertEquals("lille", data.at("/map_places/0/written_city").asString());
        assertEquals("cus_" + key, data.at("/subscription/stripe_customer").asString());
        assertEquals(List.of("visible-" + key, "null"),
                data.get("following").valueStream().map(item -> item.get("login").isNull() ? "null" : item.get("login").asString()).toList());
        assertTrue(data.at("/followers/0/login").isNull());
        assertEquals("""
                \uFEFF"Artistes";"Date";"Lieu";"Ville";"Pays";"Prix";"Note";"Avis"\r
                "\t-M- + ""Tyler, The Creator""\";"2024-05-18";"Zénith";"Lille";"France";"45,50";"4,5";"Très bien ; ""vraiment""\"\r
                """, files.get("concerts.csv"));
    }

    @Test
    void neverGivesASecretNorTheDataOfAnotherMember() throws IOException {
        UUID member = member("marie", true);
        UUID other = member("other", false);
        gig(member, "2024-05-18", "Zénith", null, null, null, "Phoenix");
        gig(other, "2024-05-18", "Zénith", "12.34", "1.5", "other-review", "Phoenix", "other-artist");
        insert("insert into follows (follower_id, followed_id) values (?, ?)", member, other);
        insert("insert into subscriptions (user_id, customer_id) values (?, ?)", other, "cus_other" + key);
        for (UUID user : List.of(member, other)) {
            insert("insert into account_tokens (token_hash, user_id, purpose, email, expires_at) values (?, ?, 'RESET_PASSWORD', 'a@b.fr', now())",
                    "secret-link-" + user, user);
            insert("insert into revoked_tokens (token_hash, user_id, expires_at) values (?, ?, now())", "secret-session-" + user, user);
        }

        Export export = tool.export(address("marie")).orElseThrow();
        String everything = String.join("\n", unzip(export).values());

        assertEquals(1, export.gigs());
        assertFalse(export.customer());
        for (String forbidden : List.of("secret-", "password", "token", "other", "12.34", other.toString())) {
            assertFalse(everything.contains(forbidden), forbidden);
        }
    }

    @Test
    void onlyAConfirmedAddressFindsAnAccount() {
        UUID member = member("marie", true);
        insert("update users set email = null, pending_email = ? where id = ?", address("marie"), member);

        assertTrue(tool.export(address("marie")).isEmpty());
        assertTrue(tool.export("marie-" + key).isEmpty());
        assertTrue(tool.export("%").isEmpty());
    }

    @Test
    void writesTheTableInTheLanguageOfTheMember() throws IOException {
        UUID member = member("mary", true);
        gig(member, "2024-05-18", "=1+1", "45.50", null, null, "AC/DC");
        insert("insert into user_preferences (user_id, language, currency) values (?, 'en', 'GBP')", member);

        assertEquals("""
                \uFEFF"Artists","Date","Venue","City","Country","Price","Rating","Review"\r
                "AC/DC","2024-05-18","\t=1+1","Lille","France","45.50","",""\r
                """, unzip(tool.export(address("mary")).orElseThrow()).get("gigs.csv"));
    }

    @Test
    void knowsEveryColumnThatBelongsToAMember() {
        Map<String, String> columns = new TreeMap<>();
        jdbcClient.sql("""
                        with recursive owned(id) as (
                            select 'users'::regclass::oid
                            union select c.conrelid from pg_constraint c join owned on c.confrelid = owned.id where c.contype = 'f')
                        select t.relname, string_agg(a.attname, ', ' order by a.attname collate "C") as columns
                        from owned join pg_class t on t.oid = owned.id
                        join pg_attribute a on a.attrelid = t.oid and a.attnum > 0 and not a.attisdropped
                        group by t.relname
                        """)
                .query(row -> {
                    columns.put(row.getString("relname"), row.getString("columns"));
                });

        assertEquals(KNOWN_COLUMNS, columns);
    }

    private UUID member(String name, boolean visible) {
        UUID id = UUID.randomUUID();
        insert("insert into users (id, login, password_hash, email, profile_public) values (?, ?, 'secret-password', ?, ?)",
                id, name + "-" + key, address(name), visible);
        return id;
    }

    private String address(String name) {
        return name + "-" + key + "@example.com";
    }

    private void gig(UUID owner, String date, String venue, String price, String rating, String review, String... artists) {
        UUID gig = UUID.randomUUID();
        insert("insert into venues (name, city, country) values (?, 'Lille', 'France') on conflict do nothing", venue);
        insert("""
                insert into gigs (id, user_id, venue_id, gig_date, price, rating, review)
                select ?, ?, id, ?::date, ?::numeric, ?::numeric, ? from venues
                where name = ? and city = 'Lille' and country = 'France'
                """, gig, owner, date, price, rating, review, venue);
        for (int position = 0; position < artists.length; position++) {
            insert("insert into artists (name) values (?) on conflict do nothing", artists[position]);
            insert("insert into gig_artists (gig_id, position, artist_id) select ?, ?, id from artists where name = ?",
                    gig, position, artists[position]);
        }
    }

    private void insert(String sql, Object... values) {
        jdbcClient.sql(sql).params(values).update();
    }

    private static Map<String, String> unzip(Export export) throws IOException {
        Map<String, String> files = new TreeMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(export.zip()), UTF_8)) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                files.put(entry.getName(), new String(zip.readAllBytes(), UTF_8));
            }
        }
        return files;
    }
}
