package com.example.backendgigsapp.service;

import com.example.backendgigsapp.dto.FeedGig;
import com.example.backendgigsapp.dto.FeedPageResponse;
import com.example.backendgigsapp.dto.FollowsResponse;
import com.example.backendgigsapp.dto.Member;
import com.example.backendgigsapp.exception.ApiException;
import com.example.backendgigsapp.repository.FollowRepository;
import com.example.backendgigsapp.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/** Any public profile can be followed, without asking its owner. */
@Service
public class FollowService {

    // A single letter would list almost everyone.
    private static final int MIN_SEARCH_LENGTH = 2;
    private static final int SEARCH_LIMIT = 10;
    private static final int LIST_LIMIT = 500;
    private static final int UPCOMING_LIMIT = 10;
    private static final int PAGE_SIZE = 20;

    private final FollowRepository followRepository;
    private final UserRepository userRepository;
    private final PublicProfileService publicProfileService;

    public FollowService(FollowRepository followRepository, UserRepository userRepository,
                         PublicProfileService publicProfileService) {
        this.followRepository = followRepository;
        this.userRepository = userRepository;
        this.publicProfileService = publicProfileService;
    }

    public List<Member> search(UUID userId, String query) {
        String text = query.trim();
        return text.length() < MIN_SEARCH_LENGTH ? List.of()
                : followRepository.search(userId, text, StatsService.today(), SEARCH_LIMIT);
    }

    public FollowsResponse getFollows(UUID userId) {
        return new FollowsResponse(
                followRepository.findFollowing(userId, StatsService.today(), LIST_LIMIT),
                followRepository.findFollowers(userId, StatsService.today(), LIST_LIMIT),
                followRepository.countFollowers(userId));
    }

    public void follow(UUID userId, String login) {
        UUID followedId = publicProfileService.requirePublic(login).getId();
        if (followedId.equals(userId)) {
            throw new ApiException(HttpStatus.CONFLICT, "OWN_PROFILE", "You cannot follow yourself.");
        }
        followRepository.follow(userId, followedId);
    }

    /** Always succeeds, so that the answer does not tell whether a private account exists. */
    public void unfollow(UUID userId, String login) {
        userRepository.findByLogin(login.trim())
                .ifPresent(followed -> followRepository.unfollow(userId, followed.getId()));
    }

    public FeedPageResponse getFeed(UUID userId, int page) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must not be negative.");
        }
        List<FeedGig> gigs = followRepository.findPastGigs(
                userId, StatsService.today(), (long) page * PAGE_SIZE, PAGE_SIZE + 1);
        boolean hasNext = gigs.size() > PAGE_SIZE;
        return new FeedPageResponse(hasNext ? List.copyOf(gigs.subList(0, PAGE_SIZE)) : gigs, page, PAGE_SIZE, hasNext);
    }

    public List<FeedGig> getUpcoming(UUID userId) {
        return followRepository.findUpcomingGigs(userId, StatsService.today(), UPCOMING_LIMIT);
    }
}
