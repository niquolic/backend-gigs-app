Feature: Subscription

  Scenario: Paying opens the advanced statistics, once
    Given member "sub-buyer" is logged in
    Then user "sub-buyer" has access: false
    When user "sub-buyer" subscribes to "YEARLY" in "GBP"
    Then the payment page asks for "gigs_premium_yearly" in "gbp"
    When user "sub-buyer" subscribes to "MONTHLY" in "USD"
    Then the payment page asks for "gigs_premium_monthly" in "usd"
    And only 1 payment page is open for "sub-buyer"
    And user "sub-buyer" has access: false
    When the payment of "sub-buyer" is accepted
    And user "sub-buyer" comes back from Stripe
    Then user "sub-buyer" has access: true
    When user "sub-buyer" subscribes to "YEARLY" in "EUR"
    Then response status is 409
    And the answer mentions "ALREADY_SUBSCRIBED"

  Scenario: A payment is seen even if the user never comes back
    Given member "sub-closed" is logged in
    When user "sub-closed" subscribes to "MONTHLY" in "EUR"
    And the payment of "sub-closed" is accepted
    And Stripe sends "customer.subscription.created" about "sub-closed"
    Then the message is answered with 204
    And user "sub-closed" has access: true

  Scenario Outline: The access follows the payments
    Given member "sub-<status>" is logged in
    And user "sub-<status>" is subscribed
    When the subscription of "sub-<status>" becomes "<status>"
    And Stripe sends "customer.subscription.updated" about "sub-<status>"
    Then user "sub-<status>" has access: <access>

    Examples:
      | status   | access |
      | past_due | true   |
      | unpaid   | false  |
      | canceled | false  |

  Scenario: A cancelled subscription stays open until the end of what is paid
    Given member "sub-leaver" is logged in
    And user "sub-leaver" is subscribed
    Then the subscription of "sub-leaver" has an end: false
    When user "sub-leaver" cancels at the end of the period
    And Stripe sends "customer.subscription.updated" about "sub-leaver"
    Then the subscription of "sub-leaver" has an end: true
    And user "sub-leaver" has access: true

  Scenario: The purchase is confirmed by email, once
    Given member "sub-confirmed" is logged in
    And user "sub-confirmed" is subscribed
    Then the customer "sub-confirmed" received the email "Your Showmory Premium subscription is active"
    And the last email of the customer "sub-confirmed" mentions "/dashboard/subscription/withdraw?lang=en"
    When user "sub-confirmed" comes back from Stripe
    And Stripe sends "customer.subscription.updated" about "sub-confirmed"
    Then the customer "sub-confirmed" received 1 emails

  Scenario: A user cancels from the website, then changes their mind
    Given member "sub-canceller" is logged in
    When user "sub-canceller" cancels their subscription
    Then response status is 409
    And the answer mentions "NO_SUBSCRIPTION"
    Given user "sub-canceller" is subscribed
    When user "sub-canceller" cancels their subscription
    Then response status is 200
    And the subscription of "sub-canceller" has an end: true
    And user "sub-canceller" has access: true
    And the payment of "sub-canceller" is refunded: false
    And the customer "sub-canceller" received the email "Your subscription is cancelled"
    When user "sub-canceller" resumes their subscription
    Then response status is 200
    And the subscription of "sub-canceller" has an end: false

  Scenario: A user withdraws in time and gets their money back
    Given member "sub-regret" is logged in
    And user "sub-regret" is subscribed
    And "sub-regret" subscribed 14 days ago
    When user "sub-regret" withdraws as "Zoé D'Été" with email "zoe@example.com"
    Then response status is 200
    And "refunded" is "199"
    And "currency" is "EUR"
    And "emailSent" is "true"
    And "zoe@example.com" received the email "Receipt of your withdrawal"
    And the payment of "sub-regret" is refunded: true
    And Stripe keeps the withdrawal of "sub-regret" by "Zoé D'Été"
    And user "sub-regret" has access: false
    When user "sub-regret" withdraws as "Zoé D'Été" with email "zoe@example.com"
    Then response status is 409
    And the answer mentions "NO_SUBSCRIPTION"

  Scenario: It is too late to withdraw
    Given member "sub-late" is logged in
    And user "sub-late" is subscribed
    And "sub-late" subscribed 19 days ago
    When user "sub-late" withdraws as "Late" with email "late@example.com"
    Then response status is 409
    And the answer mentions "WITHDRAWAL_CLOSED"
    And the payment of "sub-late" is refunded: false
    And user "sub-late" has access: true

  Scenario Outline: Neither a renewal nor a change of plan starts the time to withdraw again
    Given member "<login>" is logged in
    And user "<login>" is subscribed
    And "<login>" subscribed 30 days ago
    When the subscription of "<login>" renews for a <interval>
    And Stripe sends "customer.subscription.updated" about "<login>"
    And user "<login>" withdraws as "Late" with email "late@example.com"
    Then response status is 409
    And the answer mentions "WITHDRAWAL_CLOSED"
    And the payment of "<login>" is refunded: false
    And user "<login>" has access: true

    Examples:
      | login       | interval |
      | sub-renewed | month    |
      | sub-changed | year     |

  Scenario: A withdrawal that fails halfway can be sent again
    Given member "sub-retry" is logged in
    And user "sub-retry" is subscribed
    And Stripe refuses refunds: true
    When user "sub-retry" withdraws as "Retry" with email "retry@example.com"
    Then response status is 503
    And user "sub-retry" has access: true
    Given Stripe refuses refunds: false
    When user "sub-retry" withdraws as "Retry" with email "retry@example.com"
    Then response status is 200
    And the payment of "sub-retry" is refunded: true
    And user "sub-retry" has access: false

  Scenario: A withdrawal needs a name and a valid address
    Given member "sub-form" is logged in
    And user "sub-form" is subscribed
    When user "sub-form" withdraws as " " with email "form@example.com"
    Then response status is 400
    When user "sub-form" withdraws as "Form" with email "not-an-address"
    Then response status is 400
    And user "sub-form" has access: true

  Scenario: Without news of a renewal, the access ends after a few days
    Given member "sub-silent" is logged in
    And user "sub-silent" is subscribed
    When the period of "sub-silent" ended 2 days ago
    And user "sub-silent" comes back from Stripe
    Then user "sub-silent" has access: true
    When the period of "sub-silent" ended 4 days ago
    And user "sub-silent" comes back from Stripe
    Then user "sub-silent" has access: false

  Scenario: A yearly subscriber is warned once before the renewal
    Given member "sub-year" is logged in
    When user "sub-year" subscribes to "YEARLY" in "EUR"
    And "sub-year" pays for a year
    And user "sub-year" comes back from Stripe
    Given Stripe is down
    When Stripe sends "invoice.upcoming" about "sub-year"
    Then the message is answered with 503
    Given Stripe is back
    When Stripe sends "invoice.upcoming" about "sub-year"
    Then the message is answered with 204
    And the customer "sub-year" received the email "Your yearly subscription is about to renew"
    And the customer "sub-year" received 2 emails
    When Stripe sends "invoice.upcoming" about "sub-year"
    Then the customer "sub-year" received 2 emails

  Scenario: Monthly subscribers, and those who cancelled, are not warned
    Given member "sub-month" is logged in
    And user "sub-month" is subscribed
    When Stripe sends "invoice.upcoming" about "sub-month"
    Then the message is answered with 204
    And the customer "sub-month" received 1 emails
    Given member "sub-leaving" is logged in
    When user "sub-leaving" subscribes to "YEARLY" in "EUR"
    And "sub-leaving" pays for a year
    And user "sub-leaving" cancels their subscription
    And Stripe sends "invoice.upcoming" about "sub-leaving"
    Then the customer "sub-leaving" received the email "Your subscription is cancelled"

  Scenario: Nobody can flood Stripe
    Given member "sub-flood" is logged in
    When user "sub-flood" comes back from Stripe 31 times
    Then response status is 429
    And the answer mentions "TOO_MANY_REQUESTS"

  Scenario: Only Stripe can send messages
    Given member "sub-target" is logged in
    And user "sub-target" is subscribed
    When the subscription of "sub-target" becomes "canceled"
    And a stranger sends "customer.subscription.deleted" about "sub-target"
    Then the message is answered with 400
    And user "sub-target" has access: true
    When Stripe sends "customer.subscription.deleted" about "sub-target"
    Then the message is answered with 204
    And user "sub-target" has access: false
    When Stripe sends "customer.subscription.deleted" about an unknown customer
    Then the message is answered with 204
    When Stripe sends "invoice.paid" about "sub-target"
    Then the message is answered with 204

  Scenario: When Stripe is down, nothing is lost
    Given member "sub-unlucky" is logged in
    And user "sub-unlucky" is subscribed
    And Stripe is down
    When Stripe sends "customer.subscription.updated" about "sub-unlucky"
    Then the message is answered with 503
    And user "sub-unlucky" has access: true
    When user "sub-unlucky" subscribes to "MONTHLY" in "EUR"
    Then response status is 503
    And the answer mentions "BILLING_UNAVAILABLE"
    When user "sub-unlucky" deletes their account with password "correct-horse-123"
    Then response status is 503
    And user "sub-unlucky" has access: true

  Scenario: Deleting an account ends its subscription
    Given member "sub-deleted" is logged in
    And user "sub-deleted" is subscribed
    Then deleting "sub-deleted" ends their subscription

  Scenario: A customer who disappeared from Stripe can subscribe again
    Given member "sub-again" is logged in
    And user "sub-again" is subscribed
    When the customer of "sub-again" disappears from Stripe
    And user "sub-again" opens the portal
    Then response status is 409
    When user "sub-again" subscribes to "MONTHLY" in "EUR"
    Then the payment page asks for "gigs_premium_monthly" in "eur"
    And user "sub-again" has access: false

  Scenario: The subscription is managed in the portal
    Given member "sub-manager" is logged in
    When user "sub-manager" opens the portal
    Then response status is 409
    And the answer mentions "NO_SUBSCRIPTION"
    Given user "sub-manager" is subscribed
    When user "sub-manager" opens the portal
    Then response status is 200
    And "url" is "https://portal.test/bpc_1"

  Scenario: Unknown plans and currencies are refused
    Given member "sub-curious" is logged in
    When user "sub-curious" subscribes to "WEEKLY" in "EUR"
    Then response status is 400
    When user "sub-curious" subscribes to "MONTHLY" in "CHF"
    Then response status is 400

  Scenario: Subscriptions require a session
    When a stranger asks for "/subscription"
    Then response status is 401
    When a stranger asks for "/insights"
    Then response status is 401
    When a stranger asks for "/gigs/export"
    Then response status is 401
    When a stranger asks for "/recap?year=2024"
    Then response status is 401
