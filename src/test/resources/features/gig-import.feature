Feature: Import of many gigs

  Background:
    When user "import-a" registers with password "correct-horse-123"
    And user "import-b" registers with password "correct-horse-123"
    And user "import-a" logs in with password "correct-horse-123"
    And user "import-b" logs in with password "correct-horse-123"

  Scenario: An import is saved once, then can be cancelled without touching other gigs
    When user "import-a" adds a gig of "Kept band" at "Kept venue"
    And user "import-a" imports 120 gigs of "Ttband" at "Ttroom" as "first"
    Then the import saved 120 gigs
    And user "import-a" has 121 gigs
    When user "import-a" imports 120 gigs of "Ttband" at "Ttroom" as "first"
    Then the import saved 120 gigs
    And user "import-a" has 121 gigs
    When user "import-b" searches the artists "ttband"
    Then the suggestions are "Ttband"
    When user "import-b" cancels the import "first"
    Then user "import-a" has 121 gigs
    When user "import-a" cancels the import "first"
    Then user "import-a" has 1 gigs
    When user "import-b" searches the artists "ttband"
    Then the suggestions are ""

  Scenario: Two users can use the same import ID
    When user "import-a" imports 2 gigs of "Same id" at "Same room" as "shared"
    And user "import-b" imports 3 gigs of "Same id" at "Same room" as "shared"
    Then the import saved 3 gigs

  Scenario: Nothing is saved when one gig is invalid
    When user "import-invalid" registers with password "correct-horse-123"
    And user "import-invalid" logs in with password "correct-horse-123"
    And user "import-invalid" imports a valid gig and a gig without city as "invalid"
    Then response status is 400
    And user "import-invalid" has 0 gigs

  Scenario: Known venues and cities are completed
    When user "import-a" has 1 gigs at venue "Rrhall é" in "Rrville"
    And user "import-b" asks where the venue "RRHALL E" and the city "rrVILLE" are
    Then the known places are "RRHALL E, Rrville, France" and "France"
    When user "import-b" asks where the venue "Rrunknown" and the city "Rrnowhere" are
    Then the known places are "" and ""
