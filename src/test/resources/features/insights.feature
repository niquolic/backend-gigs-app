Feature: Advanced statistics and yearly recap

  Background:
    Given member "insider" is logged in
    And member "outsider" is logged in

  Scenario: The advanced statistics describe the past gigs of the subscriber only
    Given user "insider" is subscribed
    # Monday 1 January, Saturday 3 February, Friday 1 March 2024, then Friday 2 May 2025.
    And user "insider" has 1 gigs on "2024-01-01" with bands "Muse"
    And user "insider" has 1 gigs on "2024-02-03" with bands "Muse, Korn"
    And user "insider" has 2 gigs on "2024-03-01" with bands "Gojira"
    And user "insider" has 1 gigs on "2025-05-02" with bands "Muse, Slipknot"
    And user "insider" has 1 gigs on "2999-01-01" with bands "Nobody"
    And user "outsider" has 3 gigs on "2024-01-01" with bands "Rosalia"
    When user "insider" opens "/insights"
    Then response status is 200
    And the insights count "1 1 2 0 1 0 0 0 0 0 0 0" by month and "1 0 0 0 3 1 0" by weekday
    And "longestMonthStreak" is "3"
    And the "newBandsPerYear" are "2024/3, 2025/1"
    And the "topCities" are "Lille/France/5"
    And the "spendingPerYear" are "2024/140.0, 2025/35.0"
    And "averagePrice" is "35.0"
    And "mostExpensiveGig.gig.date" is "2025-05-02"
    When user "insider" opens "/recap?year=2025"
    Then response status is 200
    And "complete" is "true"
    And "totals.gigs" is "1"
    And "totals.bands" is "2"
    And "totals.cities" is "1"
    And "totals.spent" is "35.0"
    And "totals.averageRating" is "null"
    And "previousYearGigs" is "4"
    And "newBands" is "1"
    And the "topBands" are "Muse/1, Slipknot/1"
    And "topVenue.venue" is "Zenith"
    And "firstGig.date" is "2025-05-02"
    And "bestGig" is "null"

  Scenario: The images to share and the poster describe the past gigs, without any price
    Given member "poster" is logged in
    And user "poster" is subscribed
    When user "poster" opens "/story"
    Then response status is 404
    When user "poster" has 1 gigs on "2023-05-02" with bands "Muse"
    And user "poster" has 1 gigs on "2024-02-03" with bands "Muse, Korn"
    And user "poster" has 1 gigs on "2024-03-01" with bands "Gojira"
    And user "poster" has 1 gigs on "2999-01-01" with bands "Nobody"
    And user "poster" opens "/story"
    Then response status is 200
    And "totalGigs" is "3"
    And "bands" is "3"
    And the "topBands" are "Muse/2, Gojira/1, Korn/1"
    And the profile never mentions "price,spent,Nobody"
    When user "poster" opens "/story?year=2024"
    Then "totalGigs" is "2"
    And "topVenue.venue" is "Zenith"
    When user "poster" opens "/story?year=2012"
    Then response status is 404
    Then the poster of "poster" for 2024 shows "Muse + Korn, Gojira"
    And the profile never mentions "price"

  Scenario: The recap keeps up with the gigs, and only exists for years with gigs
    Given user "insider" is subscribed
    When user "insider" opens "/recap?year=2012"
    Then response status is 404
    And the answer mentions "NO_GIG_THAT_YEAR"
    When user "insider" has 1 gigs on "2012-06-01" with bands "Korn"
    And user "insider" opens "/recap?year=2012"
    Then response status is 200
    When user "insider" opens "/recap?year=999999999"
    Then response status is 404
    When user "insider" opens "/recap?year=abc"
    Then response status is 400

  Scenario: The best rated artists and the best gig follow the ratings
    Given member "critic" is logged in
    And user "critic" is subscribed
    When user "critic" was at "Le Splendid" in "Lille", -1 days from now, for "Muse", rated "4"
    And user "critic" was at "Le Splendid" in "Lille", -2 days from now, for "Muse, Korn", rated "5"
    And user "critic" opens "/insights"
    Then the "bestRatedBands" are "Korn/5.0/1, Muse/4.5/2"

  Scenario: The export follows the subscription
    Given member "exporter" is logged in
    When user "exporter" was at "Le Splendid" in "Lille", -1 days from now, for "Muse", rated "4"
    And user "exporter" opens "/gigs/export"
    Then response status is 403
    And the answer mentions "SUBSCRIPTION_REQUIRED"
    Given user "exporter" is subscribed
    Then the export of "exporter" holds 1 gigs

  Scenario: Without a subscription, nothing is shown
    When user "outsider" opens "/insights"
    Then response status is 403
    And the answer mentions "SUBSCRIPTION_REQUIRED"
    When user "outsider" opens "/recap?year=2024"
    Then response status is 403
    When user "outsider" opens "/recap/gigs?year=2024"
    Then response status is 403
    When user "outsider" opens "/story"
    Then response status is 403
