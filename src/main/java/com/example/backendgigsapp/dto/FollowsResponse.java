package com.example.backendgigsapp.dto;

import java.util.List;

/** Followers whose profile is private are counted, never named. */
public record FollowsResponse(List<Member> following, List<Member> followers, long followerCount) {
}
