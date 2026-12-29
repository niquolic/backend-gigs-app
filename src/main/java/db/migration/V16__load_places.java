package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.postgresql.PGConnection;
import org.postgresql.copy.CopyManager;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.zip.GZIPInputStream;

/**
 * Fills the tables of V15 with the files of resources/places. In Java because the lists are too long for a SQL file.
 * Like any migration, it must not change once it has run: a newer list needs a new one.
 */
public class V16__load_places extends BaseJavaMigration {

    @Override
    public void migrate(Context context) throws SQLException, IOException {
        Connection connection = context.getConnection();
        CopyManager copy = connection.unwrap(PGConnection.class).getCopyAPI();
        try (Statement statement = connection.createStatement()) {
            load(copy, "cities", "cities (id, name, region, country_code, latitude, longitude, population)");

            // The names become keys, and several names can have the same one.
            statement.execute("create temporary table loaded_city_names (city_id int, name text) on commit drop");
            load(copy, "city_names", "loaded_city_names");
            statement.execute("""
                    insert into city_names (city_id, name_key)
                    select distinct l.city_id, place_key(l.name) from loaded_city_names l join cities c on c.id = l.city_id
                    where place_key(l.name) not in ('', c.name_key)
                    """);

            statement.execute("create temporary table loaded_country_names (name text, country_code text) on commit drop");
            load(copy, "country_names", "loaded_country_names");
            // Two countries can share a name in different languages: it then means neither.
            statement.execute("""
                    insert into country_names (name_key, country_code)
                    select place_key(name), min(country_code) from loaded_country_names
                    group by place_key(name) having count(distinct country_code) = 1
                    """);
            // Without it, the first searches would not know how large the tables are.
            statement.execute("analyze cities, city_names, country_names");
        }
    }

    private static void load(CopyManager copy, String file, String table) throws SQLException, IOException {
        try (InputStream resource = V16__load_places.class.getResourceAsStream("/places/" + file + ".tsv.gz");
             InputStream rows = new GZIPInputStream(resource)) {
            copy.copyIn("copy " + table + " from stdin with (encoding 'UTF8')", rows);
        }
    }
}
