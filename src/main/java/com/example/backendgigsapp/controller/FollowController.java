package com.example.backendgigsapp.controller;

import com.example.backendgigsapp.dto.FeedGig;
import com.example.backendgigsapp.dto.FeedPageResponse;
import com.example.backendgigsapp.dto.FollowsResponse;
import com.example.backendgigsapp.dto.Member;
import com.example.backendgigsapp.service.FollowService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class FollowController {

    private final FollowService followService;

    public FollowController(FollowService followService) {
        this.followService = followService;
    }

    @GetMapping("/members")
    public List<Member> searchMembers(@RequestParam String q, @AuthenticationPrincipal UUID userId) {
        return followService.search(userId, q);
    }

    @GetMapping("/follows")
    public FollowsResponse getFollows(@AuthenticationPrincipal UUID userId) {
        return followService.getFollows(userId);
    }

    @PutMapping("/follows")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void follow(@RequestParam String login, @AuthenticationPrincipal UUID userId) {
        followService.follow(userId, login);
    }

    @DeleteMapping("/follows")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unfollow(@RequestParam String login, @AuthenticationPrincipal UUID userId) {
        followService.unfollow(userId, login);
    }

    @GetMapping("/feed")
    public FeedPageResponse getFeed(@RequestParam(defaultValue = "0") int page, @AuthenticationPrincipal UUID userId) {
        return followService.getFeed(userId, page);
    }

    @GetMapping("/feed/upcoming")
    public List<FeedGig> getUpcoming(@AuthenticationPrincipal UUID userId) {
        return followService.getUpcoming(userId);
    }
}
