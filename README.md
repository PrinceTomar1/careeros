# CareerOS — AI Career Intelligence Platform

[![CI](https://github.com/PrinceTomar1/careeros/actions/workflows/ci.yml/badge.svg)](https://github.com/PrinceTomar1/careeros/actions/workflows/ci.yml)

**Live demo:** https://careeros-frontend-josf.onrender.com (free tier, so the first load after idle can take a few minutes)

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
- **Career chatbot**: a chat widget on every page, personalized with the candidate's parsed resume
  profile and skills, keeping the last 12 messages of conversation context.
- **Live job search**: searches real listings via the Adzuna API, with a query suggested from the
  candidate's most recent job title or top skills.

## Tech stack

| Layer | Technology |
|---|---|
| Frontend | React 19 + TypeScript, Vite, Tailwind CSS v4, React Router, Recharts |
| Backend | Spring Boot 3.4 (Java 21), Spring Security (JWT), Spring Data JPA |
| Database | PostgreSQL 16 with the `pgvector` extension |
| Cache | Redis (job-analysis result cache, embedding cache) |
| AI | OpenAI (chat completions for extraction/evaluation, `text-embedding-3-small` for embeddings) |
| Job listings | Adzuna API |
| CI | GitHub Actions (backend tests + package, frontend lint + type-check + build) |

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
full list (database, Redis, JWT secret, AI provider/model, CORS). Live job search is optional: set
`ADZUNA_APP_ID` / `ADZUNA_APP_KEY` (free developer key from https://developer.adzuna.com) to enable it;
without them, the job-search endpoints return a clear 503 and the rest of the app works normally.
Copy `frontend/.env.example` to `frontend/.env` if your backend isn't on `http://localhost:8080`.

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

## Tests and CI

```bash
cd backend && JAVA_HOME=... mvn test      # 29 unit tests, no database or API key needed
cd frontend && npm run lint && npm run build
```

Backend tests cover the match-scoring engine (weighted score, skill overlap, experience gap,
similarity clamping, AI-failure fallback, ownership checks), interview difficulty adaptation and
answer-submission guards, auth (email normalization, bcrypt hashing, duplicate/invalid login),
JWT validation (expiry, forged and tampered tokens), and skill normalization. External dependencies
(repositories, vector store, LLM client) are mocked with Mockito.

GitHub Actions ([`.github/workflows/ci.yml`](.github/workflows/ci.yml)) runs all of the above on every
push and pull request.

## Deployment

Live at:
- Frontend: https://careeros-frontend-josf.onrender.com (Render static site)
- Backend: https://careeros-backend-vgui.onrender.com (Render web service, Docker/JDK21)
- Database: Neon (Postgres 18 + pgvector, free tier)
- Cache: Render Key Value, private-network only (free tier)
- AI: Gemini via its OpenAI-compatible endpoint (`https://generativelanguage.googleapis.com/v1beta/openai`) —
  genuinely free, no billing account required. Swapping `OpenAiClient` to point at it needed zero code
  changes, only env vars (`OPENAI_BASE_URL`, `OPENAI_API_KEY`, `AI_CHAT_MODEL=gemini-3.6-flash`,
  `AI_EMBEDDING_MODEL=gemini-embedding-001`) — proof the AI provider abstraction is genuinely swappable.

All four services are spread across two providers because each one's free tier only allows a single
free Postgres/Redis instance per account and Render's was already in use by another project.

**Render-specific gotcha**: Render's static sites don't serve `index.html` for client-side (React
Router) routes by default — a direct request to e.g. `/login` 404s. Netlify's `_redirects` file
convention does *not* work here; the fix is a rewrite route via Render's API:
`POST /v1/services/{serviceId}/routes` with `{"type":"rewrite","source":"/*","destination":"/index.html"}`.

**Cold starts**: both Render's free web service and Neon's free Postgres sleep after inactivity. The
first request after a while can take up to ~3 minutes (stacked cold starts); every request after that
is fast. Hit the site a minute or two before demoing it live.

## Known limitations

- The interview question bank is a seed set of ~50 questions across 11 topics — enough to
  demonstrate real RAG retrieval and topic/difficulty adaptation end-to-end, not an exhaustive bank.
  Add more entries to `backend/src/main/resources/seed/interview_questions.json` and restart to grow it.
- Resume/job "text extraction" accepts PDF and pasted text; DOCX is not implemented.
- There's no email verification or password reset flow — auth is JWT + bcrypt only.
