# Backend integration tests

The suite uses JUnit 5, Cucumber/Gherkin and Tzatziki to exercise the HTTP API of the real Spring Boot application against a disposable PostgreSQL database.

## Run locally

Requirements: Java 25 and Docker (Testcontainers starts the database automatically).

```bash
./gradlew test
```

Cucumber scenarios are under `src/test/resources/features`:
- `register.feature`: registration, duplicate login, password validation and default/custom preferences.
- `login.feature`: successful/failed login, JWT response, limited attempts that strangers cannot use to block a known browser, logout revocation and unauthenticated access.
- `gigs.feature`: gig CRUD, order of the bands and ownership isolation for read/update/delete.
- `gig-import.feature`: import of many gigs at once, cancellation, and places known by the other users.
- `user-preferences.feature`: preference updates, theme (kept when the mobile application does not send it) and authentication requirements.
- `email.feature`: confirmation, change and uniqueness of the email address.
- `password-reset.feature`: single-use reset links and closing of the open sessions.
- `public-profile.feature`: private by default, closed to strangers, what the other users see, login rules and login change.
- `follows.feature`: search of members, follows, feed, and what a private profile hides.
- `community.feature`: members at the same concert, pages of artists and venues, and their averages.
- `account-deletion.feature`: deletion of an account and its data, without touching other users.
- `suggestions.feature`: names shared by all users, their spelling and their order.
- `venue-stats.feature` and `year-stats.feature`: rankings, pagination and isolation between users.

`MemberDataExportTest` checks the copy of their data that a member can ask for ([member-data.md](member-data.md)). It fails when a table or a column about members is added, until someone decides whether it belongs to the copy.

Emails are kept in memory by `RecordingEmailSender`: the tests never send any.

The scenarios share one database, so each of them registers its own users. The GitHub Actions workflow runs the same task on `master` and on the pull requests that target it. It also builds the Docker image, without publishing it, and sends the list of the libraries to Dependabot.

The JWT secret of `application-test.yml` is deliberately test-only and must never be reused elsewhere.
