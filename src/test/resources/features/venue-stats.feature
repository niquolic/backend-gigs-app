Feature: Most visited venues

  Scenario: Venues are ranked, paginated by 5 and limited to the authenticated user
    Given user "venue-owner" is registered with password "correct-horse-123"
    And user "venue-other" is registered with password "correct-horse-123"
    When user "venue-owner" logs in with password "correct-horse-123"
    And user "venue-other" logs in with password "correct-horse-123"
    And user "venue-owner" has 1 gigs at venue "Zenith" in "Paris"
    And user "venue-owner" has 3 gigs at venue "Zenith" in "Lille"
    And user "venue-owner" has 4 gigs at venue "Splendid" in "Lille"
    And user "venue-owner" has 2 gigs at venue "Olympia" in "Paris"
    And user "venue-owner" has 2 gigs at venue "Bataclan" in "Paris"
    And user "venue-owner" has 1 gigs at venue "Aeronef" in "Lille"
    And user "venue-other" has 5 gigs at venue "Bikini" in "Toulouse"
    And user "venue-owner" requests page 0 of their venue stats
    Then response status is 200
    And venue stats are "Splendid/Lille=4, Zenith/Lille=3, Bataclan/Paris=2, Olympia/Paris=2, Aeronef/Lille=1" with next page true
    When user "venue-owner" requests page 1 of their venue stats
    Then venue stats are "Zenith/Paris=1" with next page false
    When user "venue-other" requests page 0 of their venue stats
    Then venue stats are "Bikini/Toulouse=5" with next page false
    When user "venue-owner" has 2 gigs at venue "Zenith" in "Paris"
    And user "venue-owner" requests page 1 of their venue stats
    Then venue stats are "Aeronef/Lille=1" with next page false

  Scenario: A negative page is rejected
    Given user "venue-negative" is registered with password "correct-horse-123"
    When user "venue-negative" logs in with password "correct-horse-123"
    And user "venue-negative" requests page -1 of their venue stats
    Then response status is 409

  Scenario: Venue stats require authentication
    When an unauthenticated client requests venue stats
    Then response status is 401
