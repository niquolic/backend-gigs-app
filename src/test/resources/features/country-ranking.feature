Feature: Country ranking

  Scenario: Countries are ranked five by five
    Given user "traveller" is registered with password "correct-horse-123"
    When user "traveller" logs in with password "correct-horse-123"
    And user "traveller" has one gig in each of "Belgique, Belgique, Allemagne, Canada, Espagne, France, Italie, Suisse"
    Then page 0 of the country ranking of "traveller" is "Belgique=2, Allemagne=1, Canada=1, Espagne=1, France=1" with next page true
    And page 1 of the country ranking of "traveller" is "Italie=1, Suisse=1" with next page false
