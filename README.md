# CareerOS — AI Career Intelligence Platform

[![CI](https://github.com/PrinceTomar1/careeros/actions/workflows/ci.yml/badge.svg)](https://github.com/PrinceTomar1/careeros/actions/workflows/ci.yml)

**Live demo:** https://princetomar1.github.io/careeros

It's hosted on free tiers, so after a quiet period the first visit takes about a minute while the
server wakes up. The page shows a "starting the server" notice, and everything is fast after that.

CareerOS is a full-stack application that matches a candidate's resume against a job description
using real embeddings and skill-overlap analysis, and runs an adaptive AI mock interview backed by
a retrieval-augmented (RAG) question bank stored in pgvector.

## What it actually does

- **Resume parsing**: upload a PDF or paste text → an LLM extracts structured education, experience,
  projects, skills, and certifications. Nothing is templated — the extraction is a live model call
  grounded strictly in the resume text.
- **Job analysis**: paste a job description → an LLM extracts required/preferred skills, experience
  requirements, responsibilities, and keywords.
- **Matching engine**: combines (a) cosine similarity between resume and job embeddings (pgvector),
  (b) required/preferred skill overlap computed from the extracted skill sets, and (c) an experience
  gap check — into a weighted overall score. The LLM is only used afterward, to write a plain-language
  explanation and recommendations *from the already-computed numbers* — it cannot change the score.
- **RAG interview agent**: a seeded knowledge base of ~50 interview questions (DSA, Java, Spring Boot,
  React, SQL, DBMS, OS, networking, OOP, system design, behavioral) is chunked, embedded, and stored
  in Postgres via `pgvector`. Each interview question is retrieved by semantic search filtered by
  topic/difficulty, not generated freely by the LLM. Difficulty and topic adapt after every answer
  based on the LLM's scored evaluation of that answer.
- **Interview feedback**: each answer is scored (correctness, technical depth, clarity, completeness)
  against the retrieved question's grading notes. The end-of-session report aggregates those scores
  into a topic breakdown, strengths/weaknesses, and a preparation plan.
- **Career chatbot**: a floating assistant on every page (`POST /api/chat`). Each request carries the
  last 12 messages of conversation history, and the system prompt is personalised with the
  candidate's parsed resume summary, skills and years of experience — so advice is specific to them.
- **Live job search**: real, current listings from the [Adzuna](https://developer.adzuna.com/) jobs
  API (`GET /api/jobs/search`), with a suggested query derived from the candidate's most recent job
  title or top skills (`GET /api/jobs/search/suggested-query`). Without Adzuna keys the endpoint
  returns a clear `503` and the rest of the app works normally.

## Tech stack

| Layer | Technology |
|---|---|
| Frontend | React 19 + TypeScript, Vite, Tailwind CSS v4, React Router, Recharts |
| Backend | Spring Boot 3.4 (Java 21), Spring Security (JWT), Spring Data JPA |
| Database | PostgreSQL 16 with the `pgvector` extension |
| Cache | Redis (job-analysis result cache, embedding cache) |
| AI | Any OpenAI-compatible API — OpenAI, or Gemini via its OpenAI-compatible endpoint in production |
| Job listings | Adzuna jobs API |
| CI | GitHub Actions — unit + Postgres/pgvector integration tests, frontend lint/build, Docker build |

## Architecture

```
frontend (React/Vite, :5173)
   │  REST + JWT bearer
   ▼
backend (Spring Boot, :8080)
   Controller → Service → Repository → Postgres
                   │
                   ├─ OpenAiClient (chat + embeddings, OpenAI-compatible)
                   ├─ VectorStore (raw JDBC over pgvector `vector` columns)
                   ├─ EmbeddingService (Redis-cached embedding calls)
                   ├─ RagRetrievalService (semantic search over knowledge_chunks)
                   └─ AdzunaClient (live job listings)
Postgres: users, resumes, candidate_profiles, skills, jobs, job_skills,
          match_analyses, knowledge_documents, knowledge_chunks (pgvector),
          interview_sessions/questions/answers/feedback/reports
Redis: job-analysis cache, embedding cache
```

Full entity list and relationships are in
[`backend/src/main/resources/db/migration/V1__init_schema.sql`](backend/src/main/resources/db/migration/V1__init_schema.sql).

## Environment variables

Copy `backend/.env.example` to `backend/.env` and fill in `OPENAI_API_KEY`. See that file for the
full list. Copy `frontend/.env.example` to `frontend/.env` if your backend isn't on
`http://localhost:8080`.

| Variable | Required | Purpose |
|---|---|---|
| `DATABASE_URL` / `DATABASE_USERNAME` / `DATABASE_PASSWORD` | yes | Postgres with the `vector` extension available (JDBC URL) |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` | no | Cache only — the app keeps working if Redis is down |
| `JWT_SECRET` | **yes in production** | HS512 signing key, 32+ bytes. The default is a public dev value |
| `CORS_ALLOWED_ORIGINS` | yes in production | Comma-separated frontend origins |
| `OPENAI_API_KEY` | yes | Key for the OpenAI-compatible provider |
| `OPENAI_BASE_URL` / `AI_CHAT_MODEL` / `AI_EMBEDDING_MODEL` / `AI_EMBEDDING_DIMENSIONS` | no | Provider endpoint and models (default OpenAI `gpt-4o-mini` / `text-embedding-3-small`, 1536 dims) |
| `AI_FALLBACK_BASE_URL` / `AI_FALLBACK_CHAT_MODEL` / `AI_FALLBACK_API_KEY` | no | A second OpenAI-compatible endpoint (e.g. Ollama at `http://ollama:11434/v1`). Chat requests go there when the primary rate-limits, errors or times out, so a free-tier daily quota running out doesn't break the app. Embeddings never fall back, because vectors from different models aren't comparable |
| `ADZUNA_APP_ID` / `ADZUNA_APP_KEY` | no | Enables live job search — free keys at [developer.adzuna.com](https://developer.adzuna.com/) |
| `ADZUNA_COUNTRY` | no | Adzuna country code, default `in` |
| `VITE_API_BASE_URL` (frontend) | yes in production | Backend URL **including** `/api`; baked in at build time |

**Note on ports**: this project's `docker-compose.yml` maps Postgres to host port **5433** and Redis
to **6380** (not the defaults) to avoid clashing with any Postgres/Redis you already run locally via
Homebrew. Adjust `backend/.env` if you change the compose file.

## Database setup

```bash
docker compose up -d          # starts Postgres (pgvector/pgvector:pg16) + Redis
```

Flyway runs automatically on backend startup and creates the full schema
(`backend/src/main/resources/db/migration/V1__init_schema.sql`) — no manual migration step needed.

## Running the backend

Requires **JDK 21** specifically — Lombok's annotation processor is not yet reliable on newer JDKs,
so pin `JAVA_HOME` even if a newer JDK is your default:

```bash
cd backend
cp .env.example .env   # then fill in OPENAI_API_KEY
set -a && source .env && set +a
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home mvn spring-boot:run
```

On first startup, `KnowledgeBaseSeedService` embeds and stores the ~50-question interview bank
(one-time cost; subsequent restarts skip already-embedded questions by content hash). If
`OPENAI_API_KEY` is unset, seeding is skipped with a warning and interviews won't have questions to
retrieve until it's configured and the app restarted.

Backend runs on `http://localhost:8080`.

## Running the frontend

```bash
cd frontend
npm install
npm run dev
```

Frontend runs on `http://localhost:5173`.

## Testing the full workflow

1. Register an account on the frontend.
2. Go to **Resume** → paste or upload a resume PDF. Wait for parsing (a live LLM call).
3. Go to **Job Analysis** → paste a real job description → **Analyze job**.
4. Click **Score match** to see the overall score, matching/missing skills, and recommendations.
5. Go to **AI Interviews** → pick the analyzed job → **Start interview**. Answer each question in
   your own words; feedback and the next (RAG-retrieved) question appear after each submission.
6. After the last question, view the final report: topic breakdown, strengths/weaknesses, and a
   prep plan.
7. Return to **Dashboard** to see aggregated stats across all analyses and interviews.

## Automated tests

| Suite | What it covers | Command |
|---|---|---|
| Unit (`MatchingServiceTest`, `InterviewServiceTest`, `AuthServiceTest`, `SkillTaxonomyServiceTest`) | Weighted match formula, clamping and fallbacks; adaptive difficulty/topic, score clamping, AI-failure fallback and report maths; registration/login rules and JWT validation | `cd backend && mvn test` |
| Integration (`CareerOsApiIntegrationTest`) | The real Spring context, security filter chain, Flyway schema and pgvector similarity against a real Postgres — full journey from register → resume → job → match → interview → report → chat, plus cross-user isolation. Only the AI provider is faked | `CAREEROS_IT_DATABASE_URL=jdbc:postgresql://localhost:5433/careeros mvn test` (with `docker compose up -d`) |
| Frontend | `oxlint` + `tsc` + production build | `cd frontend && npm run lint && npm run build` |

All of these run on every push and pull request in [GitHub Actions](.github/workflows/ci.yml),
together with a Docker build of the backend image.

## Deployment

Live at:
- Frontend: https://careeros-frontend-josf.onrender.com (Render static site)
- Backend: https://careeros-api-pvox.onrender.com (Render web service, Docker/JDK21)
- Database: Neon (Postgres 18 + pgvector, free tier)
- Cache: Render Key Value, private-network only (free tier)
- AI: Gemini via its OpenAI-compatible endpoint (`https://generativelanguage.googleapis.com/v1beta/openai`) —
  genuinely free, no billing account required. Swapping `OpenAiClient` to point at it needed zero code
  changes, only env vars (`OPENAI_BASE_URL`, `OPENAI_API_KEY`, `AI_CHAT_MODEL=gemini-flash-lite-latest`,
  `AI_EMBEDDING_MODEL=gemini-embedding-001`) — proof the AI provider abstraction is genuinely swappable.

All four services are spread across two providers because each one's free tier only allows a single
free Postgres/Redis instance per account and Render's was already in use by another project.

**Render-specific gotcha**: Render's static sites don't serve `index.html` for client-side (React
Router) routes by default — a direct request to e.g. `/login` 404s. Netlify's `_redirects` file
convention does *not* work here; the fix is a rewrite route via Render's API:
`POST /v1/services/{serviceId}/routes` with `{"type":"rewrite","source":"/*","destination":"/index.html"}`.

**Cold starts**: Render's free web service sleeps after 15 idle minutes, and Neon's free Postgres
after 5. Two things keep the wake-up short:
- The backend image ships a class data sharing archive from a build-time training run (see
  `backend/Dockerfile`), so the JVM maps most classes instead of loading them on the free tier's
  0.1 CPU.
- The frontend pings `/actuator/health` the moment the page loads, so the backend starts waking
  while the visitor is still on the sign-in page. A "starting the server" banner explains any
  wait.

## Known limitations

- The interview question bank is a seed set of ~50 questions across 11 topics — enough to
  demonstrate real RAG retrieval and topic/difficulty adaptation end-to-end, not an exhaustive bank.
  Add more entries to `backend/src/main/resources/seed/interview_questions.json` and restart to grow it.
- Resume/job "text extraction" accepts PDF and pasted text; DOCX is not implemented.
- There's no email verification or password reset flow — auth is JWT + bcrypt only.

## License

[MIT](LICENSE)
