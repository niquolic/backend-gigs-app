Feature: Following other users, and the feed of their gigs

  Scenario: Only public profiles can be found, whatever the case
    Given member "findme-open" is logged in
    And member "findme-shy" is logged in
    And member "xfindme-late" is logged in
    And user "findme-open" sets their profile to "public"
    And user "xfindme-late" sets their profile to "public"
    When user "findme-shy" looks for members named "FINDME"
    Then the members are "findme-open, xfindme-late"
    When user "findme-open" looks for members named "findme"
    Then the members are "xfindme-late"
    When user "findme-shy" looks for members named "f"
    Then the members are ""
    When user "findme-shy" looks for members named "findme_"
    Then the members are ""

  Scenario: Strangers get nothing
    When a stranger asks for "/members?q=findme"
    Then response status is 401
    When a stranger asks for "/feed"
    Then response status is 401
    When a stranger asks for "/follows"
    Then response status is 401

  Scenario: The feed shows gigs and ratings, never prices, nor what the owner hides
    Given member "feed-reader" is logged in
    And member "feed-author" is logged in
    And user "feed-author" sets their profile to "public"
    And user "feed-author" saves a gig -10 days from now rated "4.5" with review "Very personal"
    And user "feed-author" saves a gig 10 days from now rated "" with review ""
    When user "feed-reader" opens page 0 of their feed
    Then the feed comes from ""
    When user "feed-reader" follows "FEED-author"
    Then response status is 204
    When user "feed-reader" follows "feed-author"
    Then response status is 204
    When user "feed-reader" opens page 0 of their feed
    Then the feed comes from "feed-author"
    And the first gig of the feed is rated "4.5" with review ""
    And the profile never mentions "price,Very personal,userId,id,email"
    When user "feed-reader" opens the upcoming gigs of their feed
    Then the upcoming feed comes from ""
    When user "feed-author" sets their profile to "public,reviews,upcoming"
    And user "feed-reader" opens page 0 of their feed
    Then the first gig of the feed is rated "4.5" with review "Very personal"
    When user "feed-reader" opens the upcoming gigs of their feed
    Then the upcoming feed comes from "feed-author"

  Scenario: The feed mixes everyone, latest gigs first, and stops with the follow
    Given member "mix-reader" is logged in
    And member "mix-one" is logged in
    And member "mix-two" is logged in
    And user "mix-one" sets their profile to "public"
    And user "mix-two" sets their profile to "public"
    And user "mix-one" saves a gig -30 days from now rated "" with review ""
    And user "mix-two" saves a gig -20 days from now rated "" with review ""
    And user "mix-one" saves a gig -10 days from now rated "" with review ""
    When user "mix-reader" follows "mix-one"
    And user "mix-reader" follows "mix-two"
    And user "mix-reader" opens page 0 of their feed
    Then the feed comes from "mix-one, mix-two, mix-one"
    When user "mix-reader" stops following "mix-one"
    Then response status is 204
    When user "mix-reader" opens page 0 of their feed
    Then the feed comes from "mix-two"

  Scenario: The feed comes page after page
    Given member "page-reader" is logged in
    And member "page-author" is logged in
    And user "page-author" sets their profile to "public"
    And user "page-author" has 21 gigs at venue "Feed Hall" in "Lille"
    And user "page-reader" follows "page-author"
    When user "page-reader" opens page 0 of their feed
    Then the page has 20 gigs and more to come: true
    When user "page-reader" opens page 1 of their feed
    Then the page has 1 gigs and more to come: false

  Scenario: A profile that becomes private leaves the feed and the lists at once
    Given member "leave-reader" is logged in
    And member "leave-author" is logged in
    And user "leave-author" sets their profile to "public,upcoming"
    And user "leave-author" saves a gig -10 days from now rated "" with review ""
    And user "leave-author" saves a gig 10 days from now rated "" with review ""
    And user "leave-reader" follows "leave-author"
    When user "leave-author" sets their profile to "upcoming"
    And user "leave-reader" opens page 0 of their feed
    Then the feed comes from ""
    When user "leave-reader" opens the upcoming gigs of their feed
    Then the upcoming feed comes from ""
    When user "leave-reader" opens their follows
    Then they follow "" and are followed by "" among 0

  Scenario: A private follower is counted but not named
    Given member "star" is logged in
    And member "fan-open" is logged in
    And member "fan-shy" is logged in
    And user "star" sets their profile to "public"
    And user "fan-open" sets their profile to "public"
    And user "fan-open" follows "star"
    And user "fan-shy" follows "star"
    When user "star" opens their follows
    Then they follow "" and are followed by "fan-open" among 2
    When user "fan-shy" opens the profile of "star"
    Then the profile is followed: true, by 2
    When user "star" opens the profile of "star"
    Then the profile is followed: false, by 2

  Scenario: Private and unknown accounts get the same answers, and nobody follows themselves
    Given member "hidden-one" is logged in
    And member "curious" is logged in
    And user "curious" sets their profile to "public"
    When user "curious" follows "hidden-one"
    Then response status is 404
    When user "curious" follows "nobody-at-all"
    Then response status is 404
    When user "curious" stops following "hidden-one"
    Then response status is 204
    When user "curious" stops following "nobody-at-all"
    Then response status is 204
    When user "curious" follows "curious"
    Then response status is 409
    And the error code is "OWN_PROFILE"

  Scenario: Deleting an account removes its follows
    Given member "ghost" is logged in
    And member "ghost-friend" is logged in
    And user "ghost" sets their profile to "public"
    And user "ghost-friend" sets their profile to "public"
    And user "ghost" follows "ghost-friend"
    And user "ghost-friend" follows "ghost"
    When user "ghost" deletes their account with password "correct-horse-123"
    And user "ghost-friend" opens their follows
    Then they follow "" and are followed by "" among 0
