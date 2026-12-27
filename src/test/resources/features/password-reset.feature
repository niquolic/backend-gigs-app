Feature: Forgotten password

  Scenario: A user chooses a new password, which closes every session
    Given user "reset-user" has the confirmed email "reset@mail.test"
    When someone forgot the password of "RESET@mail.test"
    Then response status is 204
    And "reset@mail.test" received the email "Réinitialisation de votre mot de passe"
    When the link is used to choose the password "short"
    Then response status is 400
    When the link is used to choose the password "brand-new-password"
    Then response status is 204
    And "reset@mail.test" received the email "Votre mot de passe a été modifié"
    When user "reset-user" requests the gigs list
    Then response status is 401
    When user "reset-user" logs in with password "correct-horse-123"
    Then response status is 404
    When user "reset-user" logs in with password "brand-new-password"
    Then response status is 200
    When user "reset-user" requests the gigs list
    Then response status is 200
    When the link is used to choose the password "another-password"
    Then response status is 410

  Scenario: Only the latest link works
    Given user "reset-twice" has the confirmed email "twice@mail.test"
    When someone forgot the password of "twice@mail.test"
    And "twice@mail.test" received the email "Réinitialisation de votre mot de passe"
    And someone forgot the password of "twice@mail.test"
    And the link is used to choose the password "brand-new-password"
    Then response status is 410

  Scenario: An unknown or unconfirmed address gets the same answer and no email
    When user "reset-pending" registers with password "correct-horse-123", email "pending@mail.test" and language "fr"
    And someone forgot the password of "pending@mail.test"
    Then response status is 204
    And "pending@mail.test" received 1 emails
    When someone forgot the password of "nobody@mail.test"
    Then response status is 204
    And "nobody@mail.test" received 0 emails

  Scenario: A confirmation link cannot change a password
    When user "reset-mix" registers with password "correct-horse-123", email "mix@mail.test" and language "fr"
    And "mix@mail.test" received the email "Confirmez votre adresse email"
    And the link is used to choose the password "brand-new-password"
    Then response status is 410

  Scenario: A new password unblocks the login
    Given user "reset-blocked" has the confirmed email "blocked@mail.test"
    When user "reset-blocked" fails to log in 5 times
    And someone forgot the password of "blocked@mail.test"
    Then "blocked@mail.test" received the email "Réinitialisation de votre mot de passe"
    When the link is used to choose the password "brand-new-password"
    And user "reset-blocked" logs in with password "brand-new-password"
    Then response status is 200
