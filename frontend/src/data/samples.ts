/**
 * Sample resumes and job descriptions so visitors can try CareerOS without their own documents.
 * Every person and company here is fictional. Each resume pairs naturally with one job, so a
 * matching demo gives meaningful scores and skill gaps.
 */

export interface SampleResume {
  id: string;
  label: string;
  text: string;
}

export interface SampleJob {
  id: string;
  label: string;
  title: string;
  company: string;
  description: string;
}

export const SAMPLE_RESUMES: SampleResume[] = [
  {
    id: "backend",
    label: "Backend engineer",
    text: `Aditi Rao - Backend Software Engineer
Pune, India | aditi.rao@example.com

SUMMARY
Backend engineer with 3 years building payment and order services in Java. Comfortable owning a service from design to on-call.

EXPERIENCE
Software Engineer, Ledgerline Fintech (Jul 2022 - present)
- Built the refunds service in Java 17 and Spring Boot handling ~40k requests/minute at peak, with PostgreSQL and Redis caching.
- Moved settlement events from a cron job to Kafka consumers, cutting reconciliation delays from 6 hours to under 5 minutes.
- Added idempotency keys and an outbox table, eliminating duplicate refunds after retries.
- Containerized services with Docker and deployed to AWS ECS; set up Prometheus and Grafana dashboards and alerts.

Software Engineering Intern, Ledgerline Fintech (Jan 2022 - Jun 2022)
- Wrote REST endpoints and integration tests with JUnit 5 and Testcontainers.

PROJECTS
- Rate limiter library: token-bucket rate limiting backed by Redis Lua scripts, used by three internal services.

SKILLS
Java, Spring Boot, Spring Data JPA, PostgreSQL, Redis, Kafka, Docker, AWS (ECS, RDS, S3), REST APIs, JUnit, Testcontainers, Git, Linux

EDUCATION
B.Tech in Computer Science, Pune Institute of Technology, 2022`,
  },
  {
    id: "frontend",
    label: "Frontend engineer",
    text: `Kabir Mehta - Frontend Engineer
Bengaluru, India | kabir.mehta@example.com

SUMMARY
Frontend engineer with 2 years building fast, accessible React applications.

EXPERIENCE
Frontend Engineer, Pixelcraft Studio (Aug 2023 - present)
- Rebuilt the customer dashboard in React and TypeScript with Next.js, improving Largest Contentful Paint from 4.1s to 1.6s.
- Introduced React Query for server state, removing ~2,000 lines of hand-written caching code.
- Built a shared component library with Storybook and Tailwind CSS used by four product teams.
- Raised test coverage from 35% to 80% with Jest and React Testing Library; added Playwright end-to-end tests to CI.
- Led an accessibility pass to meet WCAG 2.1 AA (keyboard navigation, focus management, ARIA labels).

PROJECTS
- Open-source date-range picker for React with 600+ GitHub stars.

SKILLS
React, TypeScript, JavaScript, Next.js, Tailwind CSS, React Query, Redux Toolkit, Jest, React Testing Library, Playwright, Storybook, HTML, CSS, Web performance, Accessibility, Git

EDUCATION
B.E. in Information Technology, Bangalore College of Engineering, 2023`,
  },
  {
    id: "data",
    label: "Data scientist",
    text: `Sneha Iyer - Data Scientist
Chennai, India | sneha.iyer@example.com

SUMMARY
Data scientist with 2 years of experience in demand forecasting and experimentation for e-commerce.

EXPERIENCE
Data Scientist, RetailIQ Analytics (Jun 2023 - present)
- Built a gradient-boosted demand forecasting model (LightGBM) for 12,000 products, reducing stock-outs by 18%.
- Designed and analysed A/B tests for pricing and recommendations, including power analysis and guardrail metrics.
- Wrote SQL pipelines in BigQuery and scheduled them with Airflow; built Tableau dashboards for category managers.
- Deployed a churn model as a FastAPI service with MLflow model tracking.

Data Analyst Intern, RetailIQ Analytics (Jan 2023 - May 2023)
- Automated weekly sales reports in Python, saving the team about 6 hours a week.

SKILLS
Python, pandas, NumPy, scikit-learn, LightGBM, PyTorch (basic), SQL, BigQuery, Airflow, MLflow, FastAPI, Statistics, A/B testing, Tableau, Git

EDUCATION
M.Sc. in Statistics, Madras University, 2023
B.Sc. in Mathematics, 2021`,
  },
  {
    id: "student",
    label: "CS student (intern)",
    text: `Rohan Verma - Computer Science Student
Delhi, India | rohan.verma@example.com

SUMMARY
Final-year B.Tech CSE student looking for a software engineering internship. Strong in data structures and algorithms, building full-stack side projects.

EDUCATION
B.Tech in Computer Science and Engineering, North Delhi University, expected 2027. CGPA 8.6/10.

EXPERIENCE
Software Development Intern, CodeNest Labs (May 2025 - Jul 2025)
- Built REST APIs in Java with Spring Boot for an internal inventory tool, with PostgreSQL and unit tests.
- Fixed 25+ bugs reported by the QA team and wrote documentation for the API.

PROJECTS
- StudyBuddy: a React and Node.js app for study groups with real-time chat over WebSockets; 300+ users on campus.
- Pathfinding visualizer: animated BFS, DFS, Dijkstra and A* in TypeScript.
- Solved 400+ problems on LeetCode and Codeforces (Codeforces rating 1650).

SKILLS
Java, Python, C++, JavaScript, TypeScript, React, Node.js, Express, Spring Boot (basic), SQL, PostgreSQL, Git, Linux, Data Structures, Algorithms, OOP

ACHIEVEMENTS
- Winner, university hackathon 2025 (team of 4).`,
  },
];

export const SAMPLE_JOBS: SampleJob[] = [
  {
    id: "backend",
    label: "Backend engineer",
    title: "Backend Engineer",
    company: "Northwind Payments",
    description: `Northwind Payments processes card and UPI payments for 20,000 online merchants. We're hiring a Backend Engineer for our Payments Core team.

What you'll do
- Design and build high-throughput services for payments, refunds and settlements.
- Own services end to end: design, testing, deployment, monitoring and on-call.
- Improve reliability with idempotency, retries and event-driven architecture.

Requirements
- 2-4 years of backend experience with Java 17+ and Spring Boot.
- Strong SQL skills and experience with PostgreSQL.
- Experience with Kafka or another message broker.
- REST API design, Docker, and deploying to AWS or another cloud.
- Solid understanding of data structures, concurrency and testing.

Nice to have
- Redis, Kubernetes, observability tools (Prometheus, Grafana).
- Experience in fintech or payments.

Education: Bachelor's degree in Computer Science or equivalent experience.`,
  },
  {
    id: "frontend",
    label: "Frontend engineer",
    title: "Frontend Engineer",
    company: "Brightside Health",
    description: `Brightside Health builds a telemedicine platform used by 300 clinics. Join our web team to build the patient and doctor experience.

Responsibilities
- Build responsive, accessible features in React and TypeScript.
- Work with designers to turn Figma designs into reusable components.
- Keep the app fast: monitor Core Web Vitals and fix performance regressions.
- Write unit and end-to-end tests.

Requirements
- 1-3 years of professional frontend experience.
- Strong React, TypeScript, HTML and CSS skills.
- Experience with Next.js and a server-state library such as React Query.
- Testing with Jest and React Testing Library.
- Understanding of web accessibility (WCAG).

Nice to have
- Tailwind CSS, Playwright, Storybook, design systems.
- Experience with healthcare or other regulated products.`,
  },
  {
    id: "data",
    label: "Data scientist",
    title: "Data Scientist",
    company: "Kiranakart Analytics",
    description: `Kiranakart Analytics helps grocery chains decide what to stock and how to price it. We're looking for a Data Scientist to join our forecasting team.

You will
- Build and improve demand forecasting and pricing models.
- Design A/B tests and analyse their results with statistical rigour.
- Write production-quality SQL and Python pipelines.
- Present findings clearly to business stakeholders.

Requirements
- 2+ years in data science or analytics.
- Strong Python (pandas, NumPy, scikit-learn) and SQL.
- Solid statistics: hypothesis testing, regression, experiment design.
- Experience shipping a model to production.

Nice to have
- Gradient boosting (LightGBM/XGBoost), time-series forecasting.
- Airflow, Spark, MLflow, BigQuery.
- Master's degree in Statistics, Mathematics or Computer Science.`,
  },
  {
    id: "intern",
    label: "SWE intern",
    title: "Software Engineering Intern",
    company: "OpenLoop Labs",
    description: `OpenLoop Labs builds developer tools for API testing. We're hiring Software Engineering Interns for a 6-month internship.

What you'll do
- Build features across our Java backend and React frontend with mentorship from senior engineers.
- Write tests, review code and learn our deployment process.
- Ship at least one feature to production during your internship.

Requirements
- Final-year student in Computer Science or a related field.
- Strong fundamentals in data structures, algorithms and object-oriented programming.
- Programming experience in Java or Python.
- Familiarity with Git and REST APIs.

Nice to have
- Projects using React or Node.js.
- Competitive programming or hackathon experience.
- Basic SQL.`,
  },
];
