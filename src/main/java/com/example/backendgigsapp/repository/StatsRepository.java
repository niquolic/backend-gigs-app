package com.example.backendgigsapp.repository;

import com.example.backendgigsapp.entity.GigsEntity;
import com.example.backendgigsapp.entity.StatsBandsEntity;
import com.example.backendgigsapp.entity.StatsCountryEntity;
import com.example.backendgigsapp.entity.StatsVenuesEntity;
import com.example.backendgigsapp.entity.StatsYearsEntity;
import org.springframework.data.mongodb.repository.Aggregation;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Date;
import java.util.List;

public interface StatsRepository extends MongoRepository<GigsEntity, Long> {

    @Aggregation(pipeline = {
            "{$match: {'userId': ?0}}",
            "{$unwind: '$bands'}",
            "{$group: {_id: '$bands', count: {$sum: 1}}}",
            "{$sort: {count: -1, _id: 1}}",
            "{$skip: ?1}",
            "{$limit: ?2}"
    })
    List<StatsBandsEntity> findBandsByUserId(String userId, long offset, int limit);

    @Aggregation(pipeline = {
            "{$match: {'userId': ?0}}",
            "{$group: {_id: 'id', count: {$sum: 1}}}"
    })
    Long findAllByUserId(String userId);

    @Aggregation(pipeline = {
            "{$match: {date: {$gte: ?0, $lt: ?1}, userId: ?2}}",
            "{$group: {_id: null, count: {$sum: 1}}}",
            "{$project: {_id: 0, count: 1}}"
    })
    Long findByYearEqual(Date start, Date end, String userId);

    @Aggregation(pipeline = {
            "{$match: {userId: ?0}}",
            "{$group: {_id: '$country', count: {$sum: 1}}}",
            "{$sort: {count: -1}}",
            "{$limit: 5}"
    })
    List<StatsCountryEntity> findTop5CountryByUserId(String userId);

    // Venues are grouped with their city: the same name can exist in several cities.
    @Aggregation(pipeline = {
            "{$match: {userId: ?0, venue: {$nin: [null, '']}}}",
            "{$group: {_id: {venue: '$venue', city: '$city'}, count: {$sum: 1}}}",
            "{$sort: {count: -1, '_id.venue': 1, '_id.city': 1}}",
            "{$skip: ?1}",
            "{$limit: ?2}",
            "{$project: {_id: 0, venue: '$_id.venue', city: '$_id.city', count: 1}}"
    })
    List<StatsVenuesEntity> findVenuesByUserId(String userId, long offset, int limit);

    // Dates are stored as local midnight, so the year must be read in the same time zone.
    @Aggregation(pipeline = {
            "{$match: {userId: ?0, date: {$ne: null}}}",
            "{$group: {_id: {$year: {date: '$date', timezone: ?1}}, count: {$sum: 1}}}",
            "{$sort: {count: -1, _id: -1}}",
            "{$skip: ?2}",
            "{$limit: ?3}",
            "{$project: {_id: 0, year: '$_id', count: 1}}"
    })
    List<StatsYearsEntity> findYearsByUserId(String userId, String timezone, long offset, int limit);

    // Each band counts once, however many times the user has seen it.
    @Aggregation(pipeline = {
            "{$match: {userId: ?0}}",
            "{$unwind: '$bands'}",
            "{$group: {_id: '$bands'}}",
            "{$count: 'count'}"
    })
    Long countDistinctBandsByUserId(String userId);

    @Aggregation(pipeline = {
            "{$match: {'userId': ?0}}",
            "{$group: {_id: '$userId', totalPrice: {$sum: {$toDouble: '$price'}}}}"
    })
    Double findTotalPrice(String userId);

    @Aggregation(pipeline = {
            "{$match: {date: {$gte: ?0, $lt: ?1}, userId: ?2}}",
            "{$group: {_id: '$userId', totalPrice: {$sum: {$toDouble: '$price'}}}}"
    })
    Double findPriceThisYear(Date start, Date end, String userId);
}
