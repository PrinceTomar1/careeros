# CareerOS frontend

React 19 + TypeScript single-page app for CareerOS, built with Vite, Tailwind CSS v4, React Router
and Recharts. It talks to the Spring Boot backend in [`../backend`](../backend) over REST with a JWT
bearer token.

## Run locally

```bash
npm install
cp .env.example .env      # only needed if the backend isn't on http://localhost:8080
npm run dev               # http://localhost:5173
```

`VITE_API_BASE_URL` must include the `/api` suffix (e.g. `https://your-backend.example.com/api`).
Vite inlines it at **build** time, so changing it on a deployed static site needs a rebuild.

## Scripts

| Command | What it does |
|---|---|
| `npm run dev` | Dev server with hot reload |
| `npm run lint` | `oxlint` |
| `npm run build` | Type-check (`tsc -b`) and production build into `dist/` |
| `npm run preview` | Serve the production build locally |

## Structure

```
src/
  api/          axios client (attaches the JWT, signs out on 401) and typed endpoint wrappers
  context/      AuthContext — current user, login/register/logout, restored from localStorage
  components/   Layout, ProtectedRoute, ChatWidget (career chatbot), JobSearchResults, UI primitives
  pages/        Dashboard, Resume, Job analysis + match, Interview list / session / report, Login, Register
```

Each page is lazy-loaded into its own chunk (see `App.tsx`), so the login screen doesn't download the
charting library.

## Deploying

Any static host works. The app uses client-side routing, so the host must rewrite unknown paths to
`/index.html` (on Render: a `/*` → `/index.html` rewrite rule).
