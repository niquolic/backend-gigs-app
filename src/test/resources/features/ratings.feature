Feature: Gig ratings, reviews and upcoming gigs

  Scenario: A gig can have a rating and a review, and both can be removed
    Given user "rater" is registered with password "correct-horse-123"
    When user "rater" logs in with password "correct-horse-123"
    And user "rater" saves a gig -1 days from now rated "4.5" with review "  Great show  "
    Then response status is 201
    When user "rater" reads their gig
    Then response rating is "4.5" and review is "Great show"
    When user "rater" updates their gig venue to "Zenith"
    And user "rater" reads their gig
    Then response rating is "" and review is ""

  Scenario Outline: A rating outside the scale is rejected
    Given user "<login>" is registered with password "correct-horse-123"
    When user "<login>" logs in with password "correct-horse-123"
    And user "<login>" saves a gig -1 days from now rated "<rating>" with review ""
    Then response status is <status>

    Examples:
      | login       | rating | status |
      | rating-low  | 0      | 400    |
      | rating-half | 0.5    | 201    |
      | rating-step | 4.3    | 400    |
      | rating-max  | 5      | 201    |
      | rating-high | 5.5    | 400    |

  Scenario: A review is limited to 2000 characters
    Given user "long-review" is registered with password "correct-horse-123"
    When user "long-review" logs in with password "correct-horse-123"
    And user "long-review" saves a review of 2000 characters
    Then response status is 201
    When user "long-review" saves a review of 2001 characters
    Then response status is 400

  Scenario: Upcoming gigs are listed but not counted
    Given user "upcoming" is registered with password "correct-horse-123"
    When user "upcoming" logs in with password "correct-horse-123"
    And user "upcoming" saves a gig -400 days from now rated "3" with review ""
    And user "upcoming" saves a gig 0 days from now rated "4.5" with review ""
    And user "upcoming" saves a gig -1 days from now rated "4.5" with review ""
    And user "upcoming" saves a gig 1 days from now rated "1" with review ""
    Then user "upcoming" has 4 gigs in total and 3 in every ranking
    And rating stats of "upcoming" are "3.0=1, 4.5=2" with average 4.0
