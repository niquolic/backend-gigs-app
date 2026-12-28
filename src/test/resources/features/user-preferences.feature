Feature: User preferences

  Scenario: A user can update their language and currency
    Given user "preferences-user" is registered with password "correct-horse-123"
    When user "preferences-user" logs in with password "correct-horse-123"
    Then response status is 200
    When user "preferences-user" updates preferences to language "fr" and currency "USD"
    Then response status is 200
    And response preferences are language "fr" and currency "USD"

  Scenario: The theme is light until the user chooses another one, and that choice is kept
    Given user "theme-user" is registered with password "correct-horse-123"
    When user "theme-user" logs in with password "correct-horse-123"
    And user "theme-user" requests their preferences
    Then response status is 200
    And the response theme is "light"
    When user "theme-user" updates preferences to language "fr", currency "EUR" and theme "dark"
    Then response status is 200
    And the response theme is "dark"
    When user "theme-user" requests their preferences
    Then the response theme is "dark"

  Scenario: The mobile application, which does not send the theme, does not change it
    Given user "theme-mobile" is registered with password "correct-horse-123"
    When user "theme-mobile" logs in with password "correct-horse-123"
    And user "theme-mobile" updates preferences to language "fr", currency "EUR" and theme "dark"
    And user "theme-mobile" updates preferences to language "en" and currency "USD"
    Then response status is 200
    And response preferences are language "en" and currency "USD"
    And the response theme is "dark"

  Scenario: An unknown theme is refused
    Given user "theme-unknown" is registered with password "correct-horse-123"
    When user "theme-unknown" logs in with password "correct-horse-123"
    And user "theme-unknown" updates preferences to language "fr", currency "EUR" and theme "neon"
    Then response status is 400

  Scenario: Updating preferences requires authentication
    When an unauthenticated client requests the gigs list
    Then response status is 401

  Scenario: Reading preferences requires authentication
    When an unauthenticated client requests preferences
    Then response status is 401

  Scenario: Updating preferences requires authentication
    When an unauthenticated client updates preferences
    Then response status is 401
