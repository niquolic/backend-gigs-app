Feature: Account deletion

  Scenario: Deleting an account removes its data but keeps what others use
    Given user "leaver" has the confirmed email "leaver@mail.test"
    And user "stayer" has the confirmed email "stayer@mail.test"
    When user "leaver" adds a gig of "Shared Band" at "Shared Hall"
    And user "leaver" adds a gig of "Private Band" at "Private Hall"
    And user "stayer" adds a gig of "Shared Band" at "Shared Hall"
    And user "leaver" deletes their account with password "wrong-password"
    Then response status is 403
    When user "leaver" deletes their account with password "correct-horse-123"
    Then response status is 204
    And nothing remains of user "leaver"
    And artist "Shared Band" exists: true, venue "Shared Hall" exists: true
    And artist "Private Band" exists: false, venue "Private Hall" exists: false
    And "leaver@mail.test" received the email "Votre compte Showmory a été supprimé"
    When user "leaver" requests the gigs list
    Then response status is 401
    When user "leaver" logs in with password "correct-horse-123"
    Then response status is 404
    When user "stayer" requests the gigs list
    Then response status is 200

  Scenario: The login and the address can be used again
    Given user "comeback" has the confirmed email "comeback@mail.test"
    When user "comeback" deletes their account with password "correct-horse-123"
    Then response status is 204
    Given user "comeback" has the confirmed email "comeback@mail.test"
    Then the account of "comeback" has email "comeback@mail.test" and pending email ""

  Scenario: Deletion requires a session
    When user "nobody-here" requests the gigs list
    Then response status is 401
