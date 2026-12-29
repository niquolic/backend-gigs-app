package com.example.backendgigsapp.service;

import com.example.backendgigsapp.dto.GigResponse;
import com.example.backendgigsapp.dto.GigStatsResponse;
import com.example.backendgigsapp.dto.PublicGig;
import com.example.backendgigsapp.dto.PublicGigsPageResponse;
import com.example.backendgigsapp.dto.PublicProfileResponse;
import com.example.backendgigsapp.entity.UsersEntity;
import com.example.backendgigsapp.repository.FollowRepository;
import com.example.backendgigsapp.repository.SubscriptionRepository;
import com.example.backendgigsapp.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

/**
 * Profile of a user for the other users. The settings are read on every call, so that a profile made
 * private disappears at once; the gigs and the statistics come from the caches of their owner.
 */
@Service
public class PublicProfileService {

    private static final int PAGE_SIZE = 20;

    private final UserRepository userRepository;
    private final FollowRepository followRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final GigsService gigsService;
    private final StatsService statsService;

    public PublicProfileService(UserRepository userRepository, FollowRepository followRepository,
                                SubscriptionRepository subscriptionRepository, GigsService gigsService,
                                StatsService statsService) {
        this.userRepository = userRepository;
        this.followRepository = followRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.gigsService = gigsService;
        this.statsService = statsService;
    }

    public PublicProfileResponse getProfile(String login, UUID readerId) {
        UsersEntity user = requirePublic(login);
        UUID userId = user.getId();
        GigStatsResponse stats = statsService.getGigStats(userId);
        return new PublicProfileResponse(
                user.getLogin(),
                userId.equals(readerId),
                user.isProfileShowSupport() && subscriptionRepository.hasAccess(userId),
                followRepository.isFollowing(readerId, userId),
                followRepository.countFollowers(userId),
                stats.totalNumberOfGigs(),
                stats.totalNumberOfBands(),
                stats.totalNumberOfGigsThisYear(),
                statsService.getRatingStatsOfUser(userId).average(),
                statsService.getStatsOfUser(userId, 0).content(),
                statsService.getVenueStatsOfUser(userId, 0).content(),
                statsService.getGigsPerYearOfUser(userId),
                upcomingGigs(user),
                pastGigs(user, 0));
    }

    public PublicGigsPageResponse getPastGigs(String login, int page) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must not be negative.");
        }
        return pastGigs(requirePublic(login), page);
    }

    /** Same answer for an unknown login and for a private profile. */
    UsersEntity requirePublic(String login) {
        return userRepository.findByLogin(login.trim())
                .filter(UsersEntity::isProfilePublic)
                .orElseThrow(() -> new NoSuchElementException("Profile not found."));
    }

    private PublicGigsPageResponse pastGigs(UsersEntity user, int page) {
        LocalDate today = StatsService.today();
        List<PublicGig> gigs = gigsService.getGigsByUserId(user.getId()).stream()
                .filter(gig -> !gig.date().isAfter(today))
                .skip((long) page * PAGE_SIZE)
                .limit(PAGE_SIZE + 1)
                .map(gig -> toPublic(gig, user))
                .toList();
        boolean hasNext = gigs.size() > PAGE_SIZE;
        return new PublicGigsPageResponse(hasNext ? List.copyOf(gigs.subList(0, PAGE_SIZE)) : gigs,
                page, PAGE_SIZE, hasNext);
    }

    private List<PublicGig> upcomingGigs(UsersEntity user) {
        if (!user.isProfileShowUpcoming()) {
            return List.of();
        }
        LocalDate today = StatsService.today();
        return gigsService.getGigsByUserId(user.getId()).stream()
                .filter(gig -> gig.date().isAfter(today))
                .map(gig -> toPublic(gig, user))
                .toList()
                .reversed();
    }

    private static PublicGig toPublic(GigResponse gig, UsersEntity owner) {
        return new PublicGig(gig.bands(), gig.date(), gig.venue(), gig.city(), gig.country(), gig.rating(),
                owner.isProfileShowReviews() ? gig.review() : null);
    }
}
