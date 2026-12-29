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

  Scenario: Some themes come with the subscription, and are there again when it is
    Given member "theme-premium" is logged in
    When user "theme-premium" updates preferences to language "fr", currency "EUR" and theme "retro"
    Then response status is 403
    And the error code is "SUBSCRIPTION_REQUIRED"
    When user "theme-premium" requests their preferences
    Then the response theme is "light"
    Given user "theme-premium" is subscribed
    When user "theme-premium" updates preferences to language "fr", currency "EUR" and theme "retro"
    Then response status is 200
    And the response theme is "retro"
    # The subscription ends: the page still open can change something else.
    When the subscription of "theme-premium" becomes "canceled"
    And user "theme-premium" comes back from Stripe
    And user "theme-premium" requests their preferences
    Then the response theme is "light"
    When user "theme-premium" updates preferences to language "en", currency "EUR" and theme "retro"
    Then response status is 200
    And the response theme is "light"
    When user "theme-premium" updates preferences to language "fr", currency "EUR" and theme "light"
    Then the response theme is "light"
    When user "theme-premium" updates preferences to language "en", currency "EUR" and theme "coral"
    Then response status is 403
    When the subscription of "theme-premium" becomes "active"
    And user "theme-premium" comes back from Stripe
    And user "theme-premium" requests their preferences
    Then the response theme is "retro"

  Scenario: Updating preferences requires authentication
    When an unauthenticated client requests the gigs list
    Then response status is 401

  Scenario: Reading preferences requires authentication
    When an unauthenticated client requests preferences
    Then response status is 401

  Scenario: Updating preferences requires authentication
    When an unauthenticated client updates preferences
    Then response status is 401
