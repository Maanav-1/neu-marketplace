# NEU Marketplace: backend

The REST API of a marketplace where Northeastern students buy and sell second-hand things: furniture,
textbooks, bikes and so on. Sellers post listings with photos, buyers search and message them, and
administrators handle reports.

The website that uses it is in [`frontend`](../frontend) and runs at <https://neu-marketplace.vercel.app>.

**Built with** Java 17, Spring Boot 3.5 (Web, Security, Data JPA, Validation, Mail, Actuator), Flyway,
TiDB (MySQL-compatible), Azure Blob Storage and Maven. The tests use JUnit 5 and an in-memory H2 database.

## Features

- **Accounts**: sign up with any email address and a 6-digit code, or with Google. Passwords can be reset
  with an emailed code.
- **Listings**: create, edit, mark as sold, renew ("bump") and delete, with up to five photos each. Browse by
  category, condition, price and text, with sorting and pages.
- **Chat**: one conversation per buyer and listing, with unread counts. The frontend polls for new messages.
- **Saved items** and **reports** about listings, users or messages.
- **Administration**: statistics, blocking users, removing listings, reviewing reports and granting the admin
  role.
- **Scheduled clean-up** of expired codes, abandoned signups, expired listings and old deleted listings.

Posting a listing and starting a chat both require a verified email.

## Architecture

```mermaid
flowchart TB
    Browser["React app<br/>(Vercel)"] -->|"loads photos"| Blob["Azure Blob<br/>Storage"]
    Browser -->|"JSON + JWT"| API["Spring Boot API<br/>(Azure App Service)"]
    API -->|"saves photos"| Blob
    API --> DB[("TiDB")]
    API -->|"Google sign-in"| Google["Google<br/>OAuth2"]
    API -->|"codes"| SMTP["Email"]
```

It is one application in conventional layers. A request goes through the security filters to a controller, then
a service, then a repository.

| Package | Contents |
| --- | --- |
| `controller` | Endpoints and input validation |
| `service` | Business rules, transactions, email, photo storage and scheduled jobs |
| `repository`, `model` | Database queries and JPA entities |
| `dto` | Request and response bodies; entities are never returned directly |
| `security` | JWT filter, Google sign-in |
| `ratelimit` | Limits on the public account endpoints |
| `image` | Checking and resizing of uploaded photos |
| `exception` | Turns every error into the same JSON shape |

| Path | Purpose | Access |
| --- | --- | --- |
| `/api/auth` | Sign up, verify, log in, reset or change a password | Public, except changing a password |
| `/oauth2/authorization/google` | Start a Google sign-in | Public |
| `/api/listings` | Browse and manage listings, upload photos | Reading is public |
| `/api/images` | Delete a photo | Owner of the listing |
| `/api/conversations` | Inbox and messages | Participants |
| `/api/saved`, `/api/reports`, `/api/users` | Saved items, reporting, profiles | Logged in |
| `/api/admin` | Administration | Admins |
| `/actuator/health` | Is the app up, and can it reach the database? | Public |

## Engineering decisions

**Tokens that can be revoked.** Authentication uses a signed JWT, so there are no server sessions. The user is
still loaded on each request. That costs one query by primary key, and it means that blocking someone, changing
their role or resetting their password takes effect at once instead of when the token expires.

**No tokens in addresses.** After a Google sign-in the browser returns to the frontend with a random code that
works once and for 60 seconds. The frontend exchanges it for the JWT with a POST request, so the token never
ends up in browser history or in logs.

**Nobody can prepare an account for someone else.** Anyone can type another person's email into the signup form.
Only the owner receives the code, so the password sent with the code replaces the one from signup and earlier
tokens stop working. The same happens when the owner signs in with Google.

**Guessing is slow and reveals little.** A code stops working after five wrong guesses. The public account
endpoints are limited per email and per IP address. Logging in takes a password check even if the account does
not exist, so response times do not show who is registered.

**A fixed number of queries per page.** Entity graphs, batch loading and grouped counts keep the number of
queries from growing with the number of results. `QueryCountTest` counts the SQL statements and fails if an
N+1 query comes back.

**Polling that asks only for news.** The client sends the id of the newest message it has. TiDB hands out ids in
blocks per server, so a higher id does not always mean a newer message. The API therefore looks up that message's
time and returns what was written since then, with a few seconds of overlap, and the client merges by id.

**Uploads are not trusted.** The format is detected from the content and not from the file name. Photos are turned
upright, scaled down to at most 1600 pixels and encoded again as JPEG, which also removes metadata such as the GPS
position. Dimensions are checked before decoding, so a small file cannot expand to fill the memory.

**Files follow the database.** Storage is not part of a database transaction. An uploaded file is removed again
if the transaction fails, and a deleted photo's file is removed only after the transaction has committed.

**Versioned schema.** Flyway migrations define the production schema. The production database existed before them,
so it starts from a recorded baseline. `MigrationTest` runs the migrations on an empty database and on a copy of
the older schema with data in it, and then lets Hibernate check the result against the entities.

### Known limits

Rate-limit counters and Google sign-in codes are kept in memory, which suits a single server. Running several
would need a shared store for them. Chat uses polling and not WebSockets, because it is simpler and fast enough
here.

## Run it locally

You need JDK 17 or newer. Maven comes with the wrapper. Run the commands below in the `backend` folder.

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

On Windows, use `mvnw.cmd` and put quotes around `"-Dspring-boot.run.profiles=dev"`.

The API then listens on <http://localhost:8080>. The `dev` profile needs no accounts or configuration. It uses an
in-memory database that is emptied on every restart. The profile matters: without it the app starts with the
production settings.

- **Emailed codes**: run a mail catcher such as [Mailpit](https://mailpit.axllent.org) on port 1025. Without one,
  read the code from the `users` table at <http://localhost:8080/h2-console> (JDBC URL `jdbc:h2:mem:neumarketdb`,
  user `sa`, no password). Codes are never logged.
- **An admin account**: set `role` to `ADMIN` for your user in that table.
- **Photos** are checked and processed but not stored: Azure is only used in production, and a development upload
  gets a placeholder address.
- **Google sign-in** needs `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` and the redirect address
  `http://localhost:8080/login/oauth2/code/google` in the Google console. To return to a local frontend, set
  `APP_OAUTH2_AUTHORIZEDREDIRECTURI`, for example to `http://localhost:5173/oauth/callback`.

## Tests

```bash
./mvnw clean install
```

The tests need no network, database server or configuration variables. Most of them send HTTP requests to the
complete application with H2 behind it.

`MigrationTest` needs a real database and is skipped unless `MIGRATION_TEST_DB_URL` points to a MySQL or TiDB
server that accepts `root` without a password. It creates and drops its own database there. With Docker:

```bash
docker run --rm -d -p 3306:3306 -e MYSQL_ALLOW_EMPTY_PASSWORD=yes mysql:8.4
MIGRATION_TEST_DB_URL=jdbc:mysql://localhost:3306 ./mvnw test -Dtest=MigrationTest
```

## Configuration

Production reads these environment variables. No secrets are kept in this repository.

| Variable | Purpose |
| --- | --- |
| `DB_HOST`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` | TiDB connection, port 4000 with TLS |
| `JWT_SECRET` | Signs the tokens; at least 32 characters |
| `JWT_EXPIRATION` | Optional. Token lifetime in milliseconds, one hour by default |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Google sign-in |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` | SMTP server |
| `AZURE_STORAGE_CONNECTION_STRING` | Photo storage |
| `AZURE_STORAGE_CONTAINER` | Optional. Container name, `listings-images` by default |

Other settings, such as rate limits and clean-up periods, are in `src/main/resources/application.yml`.

## Deployment

The API runs on Azure App Service. A push to `main` that changes this folder starts the
[deploy workflow](../.github/workflows/main_neu-marketplace.yml), which builds the jar, runs the tests and deploys
it. Pull requests and other branches run the [test workflow](../.github/workflows/backend-tests.yml), which also
runs `MigrationTest` against MySQL and deploys nothing.

Migrations run when the app starts, so the database user must be allowed to create and alter tables. To change
the schema, add a new file to `src/main/resources/db/migration` and never edit one that has been released.

## Disclaimer

This is an independent student project. It is not affiliated with Northeastern University.
