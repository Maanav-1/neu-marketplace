# NEU Marketplace (frontend)

A marketplace built with Northeastern University students in mind, for buying and selling second-hand items and arranging the handover in a built-in chat. Anyone with a verified email address can join. This folder is the React web app. It talks to the Spring Boot REST API in [`backend`](../backend).

This is an independent student project and is not affiliated with the university.

## Features

**Browsing and selling**
- Search listings and filter them by category, condition and price
- Post a listing with up to five photos, edit it, renew it, mark it as sold or delete it
- Save listings for later
- If photos fail to upload, retry just the photos without posting the listing twice

**Accounts**
- Sign up with an email address and a 6-digit verification code, or with Google
- Reset a forgotten password with an emailed code
- When a session expires, the app returns to the same page after signing in again

**Chat**
- Buyers and sellers talk in a conversation tied to the listing
- An open chat checks for new messages every 3 seconds, asks only for the ones it doesn't have, and pauses while the tab is hidden

**Moderation**
- Signed-in users can report a listing
- Admins get a dashboard, a report queue (delete a listing, block a user, dismiss a report) and user management

## Tech stack

| Area | Tools |
| --- | --- |
| UI | React 19, TypeScript, Tailwind CSS, shadcn/ui-style components on Radix UI, Lucide icons |
| Routing | React Router 7, with every page except the home page loaded on demand |
| State | Zustand for the signed-in user, plain React state for everything else |
| API | Axios, with interceptors that add the token and handle expired sessions |
| Tooling | Vite, ESLint, Vitest, React Testing Library |

## Running it locally

You need Node 22.13 or newer, and the [backend](../backend/README.md#run-it-locally) running on `http://localhost:8080`. Run the commands in the `frontend` folder.

```bash
npm install
cp .env.example .env
npm run dev
```

The app opens on `http://localhost:5173`. The values in `.env.example` work as they are for a local backend:

| Variable | Purpose |
| --- | --- |
| `VITE_API_BASE_URL` | Base address of the REST API, including `/api` |
| `VITE_AUTH_URL` | Address of the backend itself, where Google sign-in starts |

Both end up in the public JavaScript bundle, so they must never hold secrets.

## Checks

```bash
npm test        # unit and page tests, with the API mocked
npm run lint
npm run build   # type-checks, then builds to dist/
```

The tests replace only the network layer (`src/test/mockApi.ts`), so they run the real pages, stores and Axios interceptors.

## Deployment

The site is hosted on Vercel, which builds and deploys every push to `main`, with `frontend` as the project's root directory. The two variables above are set in the Vercel project. `vercel.json` sends every address to `index.html`, so opening or refreshing a page such as `/listings/desk-lamp` works.

After a deploy, a tab that was already open may ask for a page file that no longer exists. The app catches this and offers to reload.

## Project structure

```
src/
  api/          Axios client and calls used by more than one page
  components/   Shared components, with the basic building blocks in ui/
  hooks/        Loading data, polling, toasts, session expiry
  lib/          Plain functions and constants: errors, photos, messages, listing options
  pages/        One component per route, with the admin pages in admin/
  store/        The signed-in user (Zustand)
  test/         Test setup and helpers
  types/        Types matching the API's responses
```

Tests sit next to the code they cover.
