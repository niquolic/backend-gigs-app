# Backend integration tests

The suite uses JUnit 5, Cucumber/Gherkin and Tzatziki to exercise the HTTP API of the real Spring Boot application against a disposable PostgreSQL database.

## Run locally

Requirements: Java 25 and Docker (Testcontainers starts the databases automatically).

```bash
./gradlew test
```

Cucumber scenarios are under `src/test/resources/features`:
- `register.feature`: registration, duplicate login, password validation and default/custom preferences.
- `login.feature`: successful/failed login, JWT response, logout revocation and unauthenticated access.
- `gigs.feature`: gig CRUD, order of the bands and ownership isolation for read/update/delete.
- `user-preferences.feature`: preference updates and authentication requirements.
- `venue-stats.feature` and `year-stats.feature`: rankings, pagination and isolation between users.

`MongoImportTest` checks the one-off copy from MongoDB with a temporary MongoDB container.

The scenarios share one database, so each of them registers its own users. The GitHub Actions workflow runs the same task for pull requests targeting `master`.

The JWT secret of `application-test.yml` is deliberately test-only and must never be reused elsewhere.
