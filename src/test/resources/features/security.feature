Feature: Requests that must be refused

  Scenario: What does not exist is not an error of the server
    Given member "sec-curious" is logged in
    When user "sec-curious" calls "GET" "/nowhere"
    Then response status is 404
    When user "sec-curious" calls "DELETE" "/user/account"
    Then response status is 405

  Scenario: A stranger cannot send a large request
    When a stranger sends 2000000 characters to "/login"
    Then response status is 413
    When a stranger sends 2000000 characters to "/stripe/webhook"
    Then response status is 413

  Scenario: A password longer than what is protected is refused
    When user "sec-long" registers with 40 times "é"
    Then response status is 400
    And the answer mentions "Password is too long"

  Scenario: Pages of other sites cannot call the API
    When the page "https://evil.test" asks to call "/user/account"
    Then response status is 403
