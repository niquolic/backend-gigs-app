Feature: Public profile, for the other users

  Background:
    Given member "reader" is logged in

  Scenario: Strangers see no profile, and cannot tell whether it exists
    Given user "members-only" is registered with password "correct-horse-123"
    And user "members-only" logs in with password "correct-horse-123"
    And user "members-only" sets their profile to "public"
    When a stranger opens the profile of "members-only"
    Then response status is 401
    When a stranger asks for page 0 of the gigs of "members-only"
    Then response status is 401
    When a stranger opens the profile of "nobody-at-all"
    Then response status is 401
    When user "reader" opens the profile of "members-only"
    Then response status is 200

  Scenario: A profile is private until its owner makes it public
    Given user "shy.fan" is registered with password "correct-horse-123"
    When user "reader" opens the profile of "shy.fan"
    Then response status is 404
    When user "reader" asks for page 0 of the gigs of "shy.fan"
    Then response status is 404
    When user "reader" opens the profile of "nobody-at-all"
    Then response status is 404

  Scenario: Another user sees past gigs and ratings, never prices, reviews or upcoming gigs
    Given user "open_fan" is registered with password "correct-horse-123"
    And user "open_fan" logs in with password "correct-horse-123"
    And user "open_fan" saves a gig -10 days from now rated "4.5" with review "Very personal"
    And user "open_fan" saves a gig 10 days from now rated "" with review ""
    When user "open_fan" sets their profile to "public"
    Then response status is 200
    When user "reader" opens the profile of "OPEN_FAN"
    Then response status is 200
    And the profile shows 1 past gigs and 0 upcoming gigs
    And the profile never mentions "price,Price,Very personal,userId,id,email"

  Scenario: The owner can add reviews and upcoming gigs, then close the profile
    Given user "proud-fan" is registered with password "correct-horse-123"
    And user "proud-fan" logs in with password "correct-horse-123"
    And user "proud-fan" saves a gig -10 days from now rated "4.5" with review "For everyone"
    And user "proud-fan" saves a gig 10 days from now rated "" with review ""
    When user "proud-fan" sets their profile to "public,reviews,upcoming"
    And user "reader" opens the profile of "proud-fan"
    Then the profile shows 1 past gigs and 1 upcoming gigs
    And the first public gig has the review "For everyone"
    When user "proud-fan" sets their profile to ""
    And user "reader" opens the profile of "proud-fan"
    Then response status is 404

  Scenario: A subscriber has a badge, which they can hide
    Given member "patron" is logged in
    And user "patron" sets their profile to "public"
    When user "reader" opens the profile of "patron"
    Then "supporter" is "false"
    Given user "patron" is subscribed
    When user "reader" opens the profile of "patron"
    Then "supporter" is "true"
    When user "patron" shows their support in a public profile: false
    Then "profile.showSupport" is "false"
    When user "reader" opens the profile of "patron"
    Then "supporter" is "false"
    # A request that says nothing about the badge does not change it.
    When user "patron" sets their profile to "public"
    Then "profile.showSupport" is "false"
    When user "patron" shows their support in a public profile: true
    And the subscription of "patron" becomes "canceled"
    And user "patron" comes back from Stripe
    And user "reader" opens the profile of "patron"
    Then "supporter" is "false"

  Scenario: Past gigs come page after page
    Given user "busy-fan" is registered with password "correct-horse-123"
    And user "busy-fan" logs in with password "correct-horse-123"
    And user "busy-fan" has 21 gigs at venue "Busy Hall" in "Lille"
    And user "busy-fan" sets their profile to "public"
    When user "reader" asks for page 0 of the gigs of "busy-fan"
    Then the page has 20 gigs and more to come: true
    When user "reader" asks for page 1 of the gigs of "busy-fan"
    Then the page has 1 gigs and more to come: false

  Scenario: Deleting the account removes the profile
    Given user "gone-fan" is registered with password "correct-horse-123"
    And user "gone-fan" logs in with password "correct-horse-123"
    And user "gone-fan" sets their profile to "public"
    When user "gone-fan" deletes their account with password "correct-horse-123"
    And user "reader" opens the profile of "gone-fan"
    Then response status is 404

  Scenario: A new login moves the profile
    Given user "before" is registered with password "correct-horse-123"
    And user "before" logs in with password "correct-horse-123"
    And user "before" sets their profile to "public"
    When user "reader" opens the profile of "before"
    Then response status is 200
    When user "before" changes their login to "after" with password "wrong-password"
    Then response status is 403
    When user "before" changes their login to "after" with password "correct-horse-123"
    Then response status is 200
    When user "reader" opens the profile of "after"
    Then response status is 200
    When user "reader" opens the profile of "before"
    Then response status is 404
    When user "after" logs in with password "correct-horse-123"
    Then response status is 200

  Scenario: A login already in use cannot be taken
    Given user "owner-one" is registered with password "correct-horse-123"
    And user "owner-two" is registered with password "correct-horse-123"
    And user "owner-two" logs in with password "correct-horse-123"
    When user "owner-two" changes their login to "OWNER-ONE" with password "correct-horse-123"
    Then response status is 409
    And the error code is "LOGIN_TAKEN"

  Scenario Outline: A login that does not fit in a link is refused
    When user "<login>" registers with password "correct-horse-123"
    Then response status is 400
    And the error code is "LOGIN_INVALID"

    Examples:
      | login             |
      | fan@mail.test     |
      | two words         |
      | a/b/c             |
      | ab                |
      | .hidden           |
      | émilie            |

  Scenario: An older account whose login is an email address must change it before going public
    Given user "older" is registered with password "correct-horse-123"
    And the login of "older" was "older@mail.test" before the rules
    And user "older@mail.test" logs in with password "correct-horse-123"
    When user "older@mail.test" sets their profile to "public"
    Then response status is 400
    And the error code is "LOGIN_INVALID"
    When user "reader" opens the profile of "older@mail.test"
    Then response status is 404
    When user "older@mail.test" changes their login to "older-fan" with password "correct-horse-123"
    Then response status is 200
    When user "older-fan" logs in with password "correct-horse-123"
    And user "older-fan" sets their profile to "public"
    Then response status is 200
    When user "reader" opens the profile of "older-fan"
    Then response status is 200
