Feature: User authentication

  Scenario: A registered user can log in
    Given user "login-success" is registered with password "correct-horse-123"
    When user "login-success" logs in with password "correct-horse-123"
    Then response status is 200
    And response contains a JWT

  Scenario: A wrong password is rejected
    Given user "wrong-password" is registered with password "correct-horse-123"
    When user "wrong-password" logs in with password "incorrect-password"
    Then response status is 404

  Scenario: An unknown login is rejected
    When user "unknown-user" logs in with password "correct-horse-123"
    Then response status is 404

  Scenario: A logged-out token cannot access protected endpoints
    Given user "logout-user" is registered with password "correct-horse-123"
    When user "logout-user" logs in with password "correct-horse-123"
    Then response status is 200
    When user "logout-user" logs out
    Then response status is 204
    When user "logout-user" requests the gigs list
    Then response status is 401
    And the logout of "logout-user" is in the database, without its token

  Scenario: Protected endpoints reject requests without a token
    When an unauthenticated client requests the gigs list
    Then response status is 401

  Scenario: A logout only closes its own session
    Given user "two-devices" is registered with password "correct-horse-123"
    And user "two-others" is registered with password "correct-horse-123"
    When user "two-devices" logs in with password "correct-horse-123"
    And user "two-others" logs in with password "correct-horse-123"
    And user "two-devices" logs out
    And user "two-others" requests the gigs list
    Then response status is 200

  Scenario: Too many wrong passwords block the login, even with the right one
    Given user "guessed" is registered with password "correct-horse-123"
    When user "guessed" fails to log in 5 times
    And user "GUESSED" logs in with password "correct-horse-123"
    Then response status is 429
    And the error code is "TOO_MANY_ATTEMPTS"

  Scenario: An unknown login is blocked like a real one
    When user "never-registered" fails to log in 5 times
    And user "never-registered" logs in with password "correct-horse-123"
    Then response status is 429

  Scenario: A successful login starts the count again
    Given user "clumsy" is registered with password "correct-horse-123"
    When user "clumsy" fails to log in 4 times
    And user "clumsy" logs in with password "correct-horse-123"
    Then response status is 200
    When user "clumsy" fails to log in 4 times
    And user "clumsy" logs in with password "correct-horse-123"
    Then response status is 200

  Scenario: Strangers cannot block a browser where the owner has already logged in
    Given user "famous" is registered with password "correct-horse-123"
    And user "famous" logs in with password "correct-horse-123"
    When user "famous" fails to log in 5 times
    And user "famous" logs in with password "correct-horse-123"
    Then response status is 429
    When user "famous" logs in from their known browser with password "correct-horse-123"
    Then response status is 200

  Scenario: A known browser has a limited number of attempts too
    Given user "stolen-laptop" is registered with password "correct-horse-123"
    And user "stolen-laptop" logs in with password "correct-horse-123"
    When user "stolen-laptop" fails to log in 5 times from their known browser
    And user "stolen-laptop" logs in from their known browser with password "correct-horse-123"
    Then response status is 429

  Scenario: The browser of someone else does not help
    Given user "victim" is registered with password "correct-horse-123"
    And user "attacker" is registered with password "correct-horse-123"
    And user "attacker" logs in with password "correct-horse-123"
    When user "victim" fails to log in 5 times
    And user "victim" logs in from the browser of "attacker" with password "correct-horse-123"
    Then response status is 429

  Scenario: The token of a browser does not open a session
    Given user "device-only" is registered with password "correct-horse-123"
    And user "device-only" logs in with password "correct-horse-123"
    When the browser token of "device-only" is used as a session
    Then response status is 401
