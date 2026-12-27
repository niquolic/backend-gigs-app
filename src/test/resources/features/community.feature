Feature: Concerts, artists and venues shared by the members

  Scenario: Members who were at the same place on the same day meet on one page
    Given member "there-me" is logged in
    And member "there-two" is logged in
    And member "there-shy" is logged in
    And member "there-elsewhere" is logged in
    And user "there-two" sets their profile to "public"
    And user "there-elsewhere" sets their profile to "public,reviews"
    And user "there-me" was at "Salle Été" in "Lille", -5 days from now, for "Alpha Band", rated "1"
    And user "there-two" was at "SALLE ETE" in "lille", -5 days from now, for "Beta Band, Alpha Band", rated "4"
    And user "there-shy" was at "Salle Été" in "Lille", -5 days from now, for "Secret Band", rated "5"
    And user "there-elsewhere" was at "Salle Été" in "Paris", -5 days from now, for "Alpha Band", rated "5"
    When user "there-me" opens the concert at "Salle Été" in "Lille", -5 days from now
    Then the members who were there are "there-two"
    And the concert has "Beta Band, Alpha Band", 1 members and an average of "4"
    And the profile never mentions "price,Secret Band,there-shy,Review of there-two,userId,id,email"
    When user "there-elsewhere" sets their profile to ""
    And user "there-me" opens the concert at "Salle Été" in "Paris", -5 days from now
    Then the concert has nothing to show

  Scenario: Followed members come first, and reviews follow the choice of their owner
    Given member "order-me" is logged in
    And member "order-aaa" is logged in
    And member "order-zzz" is logged in
    And user "order-aaa" sets their profile to "public"
    And user "order-zzz" sets their profile to "public,reviews"
    And user "order-aaa" was at "Order Hall" in "Lille", -5 days from now, for "Order Band", rated ""
    And user "order-zzz" was at "Order Hall" in "Lille", -5 days from now, for "Order Band", rated "3.5"
    When user "order-me" follows "order-zzz"
    And user "order-me" opens the concert at "Order Hall" in "Lille", -5 days from now
    Then the members who were there are "order-zzz, order-aaa"
    And the concert has "Order Band", 2 members and an average of "3.5"
    And the answer mentions "Review of order-zzz"
    And the profile never mentions "Review of order-aaa"

  Scenario: Who goes to an upcoming concert only shows with their agreement
    Given member "soon-me" is logged in
    And member "soon-yes" is logged in
    And member "soon-no" is logged in
    And user "soon-yes" sets their profile to "public,upcoming"
    And user "soon-no" sets their profile to "public"
    And user "soon-yes" was at "Soon Hall" in "Lille", 5 days from now, for "Soon Band", rated ""
    And user "soon-no" was at "Soon Hall" in "Lille", 5 days from now, for "Soon Band", rated ""
    When user "soon-me" opens the concert at "Soon Hall" in "Lille", 5 days from now
    Then the members who were there are "soon-yes"
    When user "soon-me" opens the artist "Soon Band"
    Then the page of "Soon Band" has 0 members, 0 concerts and an average of ""

  Scenario: The page of an artist and of a venue gather the public profiles
    Given member "page-one" is logged in
    And member "page-two" is logged in
    And member "page-shy" is logged in
    And user "page-one" sets their profile to "public"
    And user "page-two" sets their profile to "public"
    And user "page-one" was at "Gather Hall" in "Lille", -5 days from now, for "Gathér, Other", rated "4"
    And user "page-two" was at "gather hall" in "Lille", -5 days from now, for "GATHER", rated "3"
    And user "page-two" was at "Gather Hall" in "Lille", -9 days from now, for "Gathér", rated ""
    And user "page-shy" was at "Gather Hall" in "Lille", -7 days from now, for "Gathér", rated "0.5"
    When user "page-shy" opens the artist "gather"
    Then the page of "Gathér" has 2 members, 2 concerts and an average of "3.5"
    And the profile never mentions "page-shy,page-one,price"
    When user "page-shy" opens the venue "GATHER HALL" in "lille"
    Then the page of "Gather Hall" has 2 members, 2 concerts and an average of "3.5"
    And the top artist is "Gathér" with 2 concerts

  Scenario: The concerts of an artist come page after page
    Given member "many-one" is logged in
    And user "many-one" sets their profile to "public"
    And user "many-one" was at "Many Hall 1" in "Lille", -1 days from now, for "Many Band", rated ""
    And user "many-one" was at "Many Hall 2" in "Lille", -1 days from now, for "Many Band", rated ""
    And user "many-one" was at "Many Hall 3" in "Lille", -1 days from now, for "Many Band", rated ""
    And user "many-one" was at "Many Hall 4" in "Lille", -1 days from now, for "Many Band", rated ""
    And user "many-one" was at "Many Hall 5" in "Lille", -1 days from now, for "Many Band", rated ""
    And user "many-one" was at "Many Hall 6" in "Lille", -1 days from now, for "Many Band", rated ""
    And user "many-one" was at "Many Hall 7" in "Lille", -1 days from now, for "Many Band", rated ""
    And user "many-one" was at "Many Hall 8" in "Lille", -1 days from now, for "Many Band", rated ""
    And user "many-one" was at "Many Hall 9" in "Lille", -1 days from now, for "Many Band", rated ""
    And user "many-one" was at "Many Hall 10" in "Lille", -1 days from now, for "Many Band", rated ""
    And user "many-one" was at "Many Hall 11" in "Lille", -1 days from now, for "Many Band", rated ""
    When user "many-one" opens the artist "Many Band"
    Then the page of "Many Band" has 1 members, 11 concerts and an average of ""
    When user "many-one" opens page 1 of the concerts of the artist "Many Band"
    Then the page has 1 gigs and more to come: false

  Scenario: An artist that only a private member knows looks like an unknown one
    Given member "only-shy" is logged in
    And member "only-me" is logged in
    And user "only-shy" was at "Only Hall" in "Lille", -5 days from now, for "Only Band", rated "5"
    When user "only-me" opens the artist "only band"
    Then the page of "only band" has 0 members, 0 concerts and an average of ""
    When user "only-me" opens the artist "never typed"
    Then the page of "never typed" has 0 members, 0 concerts and an average of ""

  Scenario: Strangers and malformed addresses are refused
    When a stranger asks for "/artists?name=muse"
    Then response status is 401
    When a stranger asks for "/venues?name=a&city=b"
    Then response status is 401
    When a stranger asks for "/concerts?date=2024-01-01&venue=a&city=b"
    Then response status is 401
    Given member "typo" is logged in
    When user "typo" opens "/concerts?date=tomorrow&venue=a&city=b"
    Then response status is 400
    When user "typo" opens "/artists"
    Then response status is 400
