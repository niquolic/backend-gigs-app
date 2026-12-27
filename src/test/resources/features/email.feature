Feature: Email address of an account

  Scenario: The address given at registration must be confirmed
    When user "mail-new" registers with password "correct-horse-123", email "new@mail.test" and language "fr"
    Then response status is 201
    And "new@mail.test" received the email "Confirmez votre adresse email"
    And emails are stored without their token
    When user "mail-new" logs in with password "correct-horse-123"
    Then the account of "mail-new" has email "" and pending email "new@mail.test"
    When the link is used to confirm the email
    Then response status is 204
    And the account of "mail-new" has email "new@mail.test" and pending email ""
    When the link is used to confirm the email
    Then response status is 410
    And the error code is "INVALID_LINK"

  Scenario: An account without email, such as an older one, can add one
    Given user "mail-old" is registered with password "correct-horse-123"
    When user "mail-old" logs in with password "correct-horse-123"
    Then the account of "mail-old" has email "" and pending email ""
    When user "mail-old" changes their email to "old@mail.test" with password "wrong-password"
    Then response status is 403
    And the error code is "WRONG_PASSWORD"
    When user "mail-old" changes their email to "old@mail.test" with password "correct-horse-123"
    Then response status is 200
    And "old@mail.test" received the email "Confirm your email address"

  Scenario: The current address stays until the new one is confirmed, then is told about it
    Given user "mail-change" has the confirmed email "before@mail.test"
    When user "mail-change" changes their email to "after@mail.test" with password "correct-horse-123"
    Then the account of "mail-change" has email "before@mail.test" and pending email "after@mail.test"
    And "after@mail.test" received the email "Confirmez votre adresse email"
    When the link is used to confirm the email
    Then the account of "mail-change" has email "after@mail.test" and pending email ""
    And "before@mail.test" received the email "L’adresse email de votre compte a été modifiée"

  Scenario: Changing the address again cancels the former link
    When user "mail-typo" registers with password "correct-horse-123", email "typo@mail.test" and language "fr"
    And "typo@mail.test" received the email "Confirmez votre adresse email"
    And user "mail-typo" logs in with password "correct-horse-123"
    And user "mail-typo" changes their email to "right@mail.test" with password "correct-horse-123"
    And the link is used to confirm the email
    Then response status is 410
    And the account of "mail-typo" has email "" and pending email "right@mail.test"

  Scenario: One address belongs to one account, whatever its case, without telling at registration
    Given user "mail-owner" has the confirmed email "shared@mail.test"
    When user "mail-other" registers with password "correct-horse-123", email "Shared@mail.test" and language "fr"
    Then response status is 201
    And "Shared@mail.test" received the email "Confirmez votre adresse email"
    When the link is used to confirm the email
    Then response status is 409
    And the error code is "EMAIL_TAKEN"

  Scenario: An expired link is refused
    When user "mail-late" registers with password "correct-horse-123", email "late@mail.test" and language "fr"
    And "late@mail.test" received the email "Confirmez votre adresse email"
    And the link expires
    And the link is used to confirm the email
    Then response status is 410

  Scenario: The number of emails sent to one address is limited
    When user "mail-flood" registers with password "correct-horse-123", email "flood@mail.test" and language "fr"
    And user "mail-flood" logs in with password "correct-horse-123"
    And user "mail-flood" asks for a new confirmation email
    And user "mail-flood" asks for a new confirmation email
    Then response status is 204
    When user "mail-flood" asks for a new confirmation email
    Then response status is 429
    And "flood@mail.test" received 3 emails

  Scenario: A mail provider that is down does not prevent registration
    When user "mail-down" registers with password "correct-horse-123", email "broken@mail.test" and language "fr"
    Then response status is 201
    When user "mail-down" logs in with password "correct-horse-123"
    And user "mail-down" asks for a new confirmation email
    Then response status is 503
    And the error code is "EMAIL_NOT_SENT"

  Scenario: An invalid address is refused
    When user "mail-invalid" registers with password "correct-horse-123", email "not an address" and language "fr"
    Then response status is 400

  Scenario: Emails follow the language chosen in the preferences
    When user "mail-lang" registers with password "correct-horse-123", email "lang@mail.test" and language "fr"
    Then "lang@mail.test" received the email "Confirmez votre adresse email"
    When user "mail-lang" logs in with password "correct-horse-123"
    And user "mail-lang" updates preferences to language "en" and currency "EUR"
    And user "mail-lang" asks for a new confirmation email
    Then "lang@mail.test" received the email "Confirm your email address"
    When the link is used to confirm the email
    And someone forgot the password of "lang@mail.test"
    Then "lang@mail.test" received the email "Reset your password"
    When the link is used to choose the password "brand-new-password"
    Then "lang@mail.test" received the email "Your password has been changed"
