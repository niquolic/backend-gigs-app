Feature: Years with the most gigs and number of bands seen

  Scenario: Years are ranked, paginated by 5 and limited to the authenticated user
    Given user "year-owner" is registered with password "correct-horse-123"
    And user "year-other" is registered with password "correct-horse-123"
    When user "year-owner" logs in with password "correct-horse-123"
    And user "year-other" logs in with password "correct-horse-123"
    And user "year-owner" has 3 gigs on "2019-01-01" with bands "Architects, Gojira"
    And user "year-owner" has 2 gigs on "2022-12-31" with bands "Gojira"
    And user "year-owner" has 2 gigs on "2023-06-15" with bands "Slipknot"
    And user "year-owner" has 1 gigs on "2016-06-15" with bands "Korn"
    And user "year-owner" has 1 gigs on "2017-06-15" with bands "Korn"
    And user "year-owner" has 1 gigs on "2018-06-15" with bands "Korn"
    And user "year-other" has 4 gigs on "2010-06-15" with bands "Muse"
    And user "year-owner" requests page 0 of their year stats
    Then response status is 200
    And year stats are "2019=3, 2023=2, 2022=2, 2018=1, 2017=1" with next page true
    When user "year-owner" requests page 1 of their year stats
    Then year stats are "2016=1" with next page false
    And user "year-owner" has seen 4 different bands
    And user "year-other" has seen 1 different bands
    When user "year-owner" has 3 gigs on "2016-01-01" with bands "Muse"
    And user "year-owner" requests page 0 of their year stats
    Then year stats are "2016=4, 2019=3, 2023=2, 2022=2, 2018=1" with next page true
    And user "year-owner" has seen 5 different bands

  Scenario: A negative page is rejected
    Given user "year-negative" is registered with password "correct-horse-123"
    When user "year-negative" logs in with password "correct-horse-123"
    Then user "year-negative" has seen 0 different bands
    When user "year-negative" requests page -1 of their year stats
    Then response status is 409

  Scenario: Year stats require authentication
    When an unauthenticated client requests year stats
    Then response status is 401
