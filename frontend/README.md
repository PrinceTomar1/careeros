# CareerOS — Frontend

React 19 + TypeScript single-page app for CareerOS, built with Vite and Tailwind CSS v4.
See the [root README](../README.md) for the full architecture and backend setup.

## Pages

| Route | Page | What it does |
|---|---|---|
| `/login`, `/register` | Auth | JWT sign-in / sign-up; expired tokens trigger automatic sign-out |
| `/dashboard` | Dashboard | Aggregated match and interview stats (Recharts) |
| `/resume` | Resume | Upload a PDF or paste text; shows the AI-extracted profile and live jobs matching it |
| `/jobs` | Job Analysis | Analyze a job description, score a match, and search live job listings |
| `/interviews` | Interviews | Start an adaptive mock interview for an analyzed job |
| `/interviews/:id` | Interview session | Answer questions and get per-answer feedback |
| `/interviews/:id/report` | Report | Topic breakdown, strengths/weaknesses, prep plan |

A floating **career chatbot** (`ChatWidget`) is available on every signed-in page.

## Structure

```
src/
  api/          axios client (JWT bearer + 401 handling), typed endpoints and DTO types
  context/      AuthContext — session state persisted in localStorage
  components/   Layout, ProtectedRoute, ChatWidget, JobSearchResults, shared UI primitives
  pages/        one component per route (chart pages are lazy-loaded)
```

## Running locally

```bash
npm install
cp .env.example .env   # only needed if the backend isn't on http://localhost:8080
npm run dev            # http://localhost:5173
```

| Script | Purpose |
|---|---|
| `npm run dev` | Vite dev server with HMR |
| `npm run build` | Type-check (`tsc -b`) and production build to `dist/` |
| `npm run lint` | Lint with Oxlint |
| `npm run preview` | Serve the production build locally |

`VITE_API_BASE_URL` (default `http://localhost:8080/api`) points the app at the backend.
