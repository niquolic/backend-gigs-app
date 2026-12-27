Feature: Suggestions shared by all users

  Background:
    When user "suggest-a" registers with password "correct-horse-123"
    And user "suggest-b" registers with password "correct-horse-123"
    And user "suggest-a" logs in with password "correct-horse-123"
    And user "suggest-b" logs in with password "correct-horse-123"

  Scenario: An artist and a venue entered by one user are suggested to another
    When user "suggest-a" adds a gig of "Zzarchitects" at "Zzolympia"
    And user "suggest-b" searches the artists "zzarch"
    Then the suggestions are "Zzarchitects"
    When user "suggest-b" searches the venues "zzoly"
    Then the suggestions are "Zzolympia, Lille, France"
    When user "suggest-b" searches the cities "lil"
    Then the suggestions are "Lille"
    When user "suggest-b" searches the countries "fra"
    Then the suggestions are "France"
    When user "suggest-b" requests the gigs list
    Then the gigs list is empty

  Scenario: Case and accents do not matter, and the most used spelling is suggested once
    When user "suggest-a" adds a gig of "yyBeyonce" at "Yyhall"
    And user "suggest-b" adds a gig of "YyBeyoncé" at "Yyhall"
    And user "suggest-b" adds a gig of "YyBeyoncé" at "yyhall"
    And user "suggest-a" searches the artists "YYBEYONCÉ"
    Then the suggestions are "YyBeyoncé"
    When user "suggest-a" searches the venues "yyhall"
    Then the suggestions are "Yyhall, Lille, France"

  Scenario: The most used names come first, counting users and not gigs
    When user "suggest-a" adds a gig of "Xxband typo" at "Xxroom"
    And user "suggest-a" adds a gig of "Xxband typo" at "Xxroom"
    And user "suggest-a" adds a gig of "Xxband typo" at "Xxroom"
    And user "suggest-a" adds a gig of "The Xxband" at "Xxroom"
    And user "suggest-b" adds a gig of "The Xxband" at "Xxroom"
    And user "suggest-b" searches the artists "xxband"
    Then the suggestions are "The Xxband | Xxband typo"
    When user "suggest-b" searches the artists "xx_"
    Then the suggestions are ""

  Scenario: The start of a word matters more than the number of users
    When user "suggest-a" adds a gig of "Samuvv" at "Vvroom"
    And user "suggest-b" adds a gig of "Samuvv" at "Vvroom"
    And user "suggest-a" adds a gig of "Muvv" at "Vvroom"
    And user "suggest-b" searches the artists "muvv"
    Then the suggestions are "Muvv | Samuvv"

  Scenario: A corrected or deleted name is not suggested anymore
    When user "suggest-a" adds a gig of "Uuband" at "Uutypo"
    And user "suggest-a" corrects their gig to "Uuband fixed" at "Uuroom"
    And user "suggest-b" searches the artists "uuband"
    Then the suggestions are "Uuband fixed"
    When user "suggest-b" searches the venues "uu"
    Then the suggestions are "Uuroom, Lille, France"
    When user "suggest-a" deletes their gig
    And user "suggest-b" searches the venues "uu"
    Then the suggestions are ""

  Scenario: A name that no gig uses anymore is not suggested
    When user "suggest-a" adds a gig of "Wwtypo" at "Wwroom"
    And user "suggest-a" deletes their account with password "correct-horse-123"
    And user "suggest-b" searches the artists "wwtypo"
    Then the suggestions are ""

  Scenario: Suggestions need at least two letters and an account
    When user "suggest-b" searches the artists "a"
    Then the suggestions are ""
    When an unauthenticated client searches the artists
    Then response status is 401
