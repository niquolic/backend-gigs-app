package com.example.backendgigsapp.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.UUID;

/**
 * Number of different users of each artist and venue, which orders the suggestions. Counting users and
 * not gigs, one person cannot push a name up alone. To call in the transaction that changes gigs.
 */
@Repository
public class PopularityRepository {

    private final JdbcClient jdbcClient;

    public PopularityRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    // Rows are locked in the order of their IDs, artists first: two users who save the same names
    // at the same time wait for each other instead of ending in a deadlock.
    public void refresh(Collection<UUID> artistIds, Collection<UUID> venueIds) {
        if (!artistIds.isEmpty()) {
            jdbcClient.sql("""
                            with locked as (select id from artists where id in (:ids) order by id for no key update)
                            update artists a set user_count = (
                                select count(distinct g.user_id) from gig_artists ga
                                join gigs g on g.id = ga.gig_id where ga.artist_id = a.id)
                            from locked where a.id = locked.id
                            """)
                    .param("ids", artistIds).update();
        }
        if (!venueIds.isEmpty()) {
            jdbcClient.sql("""
                            with locked as (select id from venues where id in (:ids) order by id for no key update)
                            update venues v set user_count = (
                                select count(distinct g.user_id) from gigs g where g.venue_id = v.id)
                            from locked where v.id = locked.id
                            """)
                    .param("ids", venueIds).update();
        }
    }
}
