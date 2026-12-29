Feature: Map of the gigs

  Scenario: The spellings of a city make one place, and only past gigs count
    Given member "mapper" is logged in
    And user "mapper" is subscribed
    When user "mapper" was in these cities:
      | city              | country     | date       |
      | Londres           | Angleterre  | 2024-03-01 |
      | London            | UK          | 2024-01-01 |
      | londres           | Royaume-Uni | 2024-02-01 |
      | Clisson           | France      | 2024-06-27 |
      | Villeneuve d'Ascq | france      | 2023-02-01 |
      | Berlin            | Allemagne   | 2999-01-01 |
    And user "mapper" opens "/map"
    Then response status is 200
    And the map shows "Londres (GB) 3, Clisson (FR) 1, Villeneuve d'Ascq (FR) 1"
    And the countries of the map are "GB 3, FR 2"
    And nothing is left to place
    And "home" is "null"
    And "travelled" is "null"

  Scenario: The kilometres are return trips from the home, and a festival is one trip
    Given member "roadie" is logged in
    And user "roadie" is subscribed
    When user "roadie" was in these cities:
      | city    | country | date       |
      | Lille   | France  | 2024-01-10 |
      | Paris   | France  | 2024-02-10 |
      | Paris   | France  | 2024-02-10 |
      | Clisson | France  | 2024-06-27 |
      | Clisson | France  | 2024-06-28 |
      | Clisson | France  | 2024-06-29 |
      | Lille   | France  | 2024-09-10 |
    And user "roadie" lives in "Paris"
    Then response status is 204
    When user "roadie" opens "/map"
    Then "home.name" is "Paris"
    # About 204 km to Lille, twice, and 334 km to Clisson, once.
    And the distances of the map are "Clisson 334, Lille 204, Paris 0"
    And the member travelled about 1484 km
    When user "roadie" forgets their home
    Then response status is 204
    When user "roadie" opens "/map"
    Then "travelled" is "null"

  Scenario: What is not certain waits for the member
    Given member "careful" is logged in
    And user "careful" is subscribed
    When user "careful" was in these cities:
      | city           | country      | date       |
      | Saint-Denis    | France       | 2024-01-10 |
      | Anvers         | France       | 2024-02-10 |
      | Trifouillis    | France       | 2024-03-10 |
      | Paris          | Syldavie     | 2024-04-10 |
    And user "careful" opens "/map"
    Then the map shows ""
    And the cities left to place are "Anvers UNKNOWN_CITY, Paris UNKNOWN_COUNTRY, Saint-Denis SEVERAL_CITIES, Trifouillis UNKNOWN_CITY"
    And the candidates for "Saint-Denis" start with "La Réunion, Seine-Saint-Denis"
    And the countries of the map are "FR 3"
    When user "careful" says that "ANVERS" in "France" is "Antwerp"
    Then response status is 204
    When user "careful" opens "/map"
    Then the map shows "Anvers (BE) 1"
    And the countries of the map are "FR 2, BE 1"

  Scenario: A choice only holds for the member who made it, and for the cities of their gigs
    Given member "chooser" is logged in
    And user "chooser" is subscribed
    And member "neighbour" is logged in
    And user "neighbour" is subscribed
    When user "chooser" was in these cities:
      | city    | country | date       |
      | Newport | Wales   | 2024-01-10 |
    And user "neighbour" was in these cities:
      | city    | country | date       |
      | Newport | Wales   | 2024-01-10 |
    And user "chooser" says that "Newport" in "Wales" is "Newport"
    And user "chooser" says that "Atlantis" in "Wales" is "Newport"
    Then "chooser" has 1 choices of cities
    When user "neighbour" opens "/map"
    Then the cities left to place are "Newport SEVERAL_CITIES"

  Scenario: Cities are searched by any of their names, the largest first
    Given member "searcher" is logged in
    And user "searcher" is subscribed
    When user "searcher" opens "/map/cities?q=lond"
    Then the first city found is "London" in "GB"
    When user "searcher" opens "/map/cities?q=st malo"
    Then the first city found is "Saint-Malo" in "FR"
    When user "searcher" opens "/map/cities?q=l"
    Then no city is found
    When user "searcher" opens "/map/cities?q=--"
    Then no city is found

  Scenario: The map is for subscribers
    Given member "visitor" is logged in
    When user "visitor" opens "/map"
    Then response status is 403
    And the answer mentions "SUBSCRIPTION_REQUIRED"
    When user "visitor" opens "/map/cities?q=paris"
    Then response status is 403
    When user "visitor" chooses the home 2988507
    Then response status is 403
    When user "visitor" was in these cities:
      | city  | country | date       |
      | Paris | France  | 2024-01-10 |
    And user "visitor" says that "Paris" in "France" is the city 2988507
    Then response status is 403
    # A former subscriber can still remove the city they gave.
    When user "visitor" forgets their home
    Then response status is 204

  Scenario: A city that does not exist is refused
    Given member "mistaken" is logged in
    And user "mistaken" is subscribed
    When user "mistaken" chooses the home 1
    Then response status is 404
    And the answer mentions "CITY_NOT_FOUND"
    When user "mistaken" says that "" in "France" is the city 2988507
    Then response status is 400

  Scenario: The places of a member are deleted with their account, and never shown to the others
    Given member "homebody" is logged in
    And user "homebody" is subscribed
    When user "homebody" was in these cities:
      | city        | country | date       |
      | Saint-Denis | France  | 2024-01-10 |
    And user "homebody" lives in "Clisson"
    And user "homebody" says that "Saint-Denis" in "France" is "Saint-Denis"
    And user "homebody" sets their profile to "public"
    And member "onlooker" is logged in
    And user "onlooker" opens the profile of "homebody"
    Then response status is 200
    And the profile never mentions "Clisson"
    When user "homebody" deletes their account with password "correct-horse-123"
    Then response status is 204
    And nothing remains of user "homebody"
