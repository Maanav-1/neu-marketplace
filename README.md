# NEU Marketplace

[![Backend](https://github.com/Maanav-1/neu-marketplace/actions/workflows/main_neu-marketplace.yml/badge.svg?branch=main)](https://github.com/Maanav-1/neu-marketplace/actions/workflows/main_neu-marketplace.yml)
[![Frontend](https://github.com/Maanav-1/neu-marketplace/actions/workflows/frontend-tests.yml/badge.svg?branch=main)](https://github.com/Maanav-1/neu-marketplace/actions/workflows/frontend-tests.yml)

A marketplace built with Northeastern University students in mind, for buying and selling second-hand
furniture, textbooks, bikes and more. Post a listing with photos, search what others are selling, and arrange
the handover in the built-in chat.

**Live at <https://neu-marketplace.vercel.app>**

![The home page, with categories, filters and a grid of items for sale](docs/home.png)

This is an independent student project and is not affiliated with the university.

## What it does

- **Listings** with up to five photos, and search by text, category, condition and price
- **Accounts** with an emailed verification code or Google sign-in
- **Chat** between buyer and seller, tied to the listing
- **Saved items** and **reports**
- **Admin tools** for reviewing reports, blocking users and removing listings

## How it fits together

```mermaid
flowchart TB
    Browser["React app<br/>(Vercel)"] -->|"loads photos"| Blob["Azure Blob<br/>Storage"]
    Browser -->|"JSON + JWT"| API["Spring Boot API<br/>(Azure App Service)"]
    API -->|"saves photos"| Blob
    API --> DB[("TiDB")]
    API -->|"Google sign-in"| Google["Google<br/>OAuth2"]
    API -->|"codes"| SMTP["Email"]
```

| Folder | What it is | Built with | Details |
| --- | --- | --- | --- |
| [`frontend`](frontend) | The website | React 19, TypeScript, Vite, Tailwind CSS | [README](frontend/README.md) |
| [`backend`](backend) | The REST API | Java 17, Spring Boot 3.5, Flyway, TiDB | [README](backend/README.md), including the engineering decisions |

## Running it locally

You need JDK 17 or newer and Node 22.13 or newer. Start the API, which needs no other setup because it uses an
in-memory database in development. On Windows, see the [backend README](backend/README.md#run-it-locally).

```bash
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

Then start the website in a second terminal:

```bash
cd frontend
npm install
cp .env.example .env
npm run dev
```

The website opens on `http://localhost:5173`. Posting and chatting need a code sent by email; the
[backend README](backend/README.md#run-it-locally) explains how to read it locally.

## Tests and deployment

Pull requests run the tests of whichever folder they change. A push to `main` deploys:

| Changed | Deployed by | To |
| --- | --- | --- |
| `frontend/` | Vercel, with `frontend` as the project's root directory | Vercel |
| `backend/` | [GitHub Actions](.github/workflows/main_neu-marketplace.yml), after the tests pass | Azure App Service |

Production keys and passwords are stored in Azure's settings, never in this repository. GitHub holds only the Azure IDs
used to deploy, and Vercel only the API's addresses.
