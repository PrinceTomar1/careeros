CREATE EXTENSION IF NOT EXISTS vector;
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- ==================== USERS ====================
CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ==================== SKILLS (canonical taxonomy) ====================
CREATE TABLE skills (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(150) NOT NULL UNIQUE,
    normalized_name VARCHAR(150) NOT NULL UNIQUE,
    category VARCHAR(80)
);

-- ==================== RESUME ====================
CREATE TABLE resumes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    original_filename VARCHAR(255),
    raw_text TEXT NOT NULL,
    source_type VARCHAR(20) NOT NULL DEFAULT 'PASTE',
    status VARCHAR(20) NOT NULL DEFAULT 'PARSED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_resumes_user ON resumes(user_id);

CREATE TABLE candidate_profiles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    resume_id UUID NOT NULL REFERENCES resumes(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    summary TEXT,
    education JSONB NOT NULL DEFAULT '[]',
    experience JSONB NOT NULL DEFAULT '[]',
    projects JSONB NOT NULL DEFAULT '[]',
    certifications JSONB NOT NULL DEFAULT '[]',
    achievements JSONB NOT NULL DEFAULT '[]',
    total_experience_years NUMERIC(4,1) DEFAULT 0,
    embedding vector(1536),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_candidate_profiles_user ON candidate_profiles(user_id);
CREATE UNIQUE INDEX idx_candidate_profiles_resume ON candidate_profiles(resume_id);

CREATE TABLE candidate_skills (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    candidate_profile_id UUID NOT NULL REFERENCES candidate_profiles(id) ON DELETE CASCADE,
    skill_id UUID NOT NULL REFERENCES skills(id),
    proficiency VARCHAR(20),
    evidence TEXT,
    UNIQUE(candidate_profile_id, skill_id)
);
CREATE INDEX idx_candidate_skills_profile ON candidate_skills(candidate_profile_id);

-- ==================== JOB ====================
CREATE TABLE jobs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(255),
    company VARCHAR(255),
    raw_description TEXT NOT NULL,
    source_type VARCHAR(20) NOT NULL DEFAULT 'PASTE',
    min_experience_years NUMERIC(4,1),
    max_experience_years NUMERIC(4,1),
    education_requirement VARCHAR(255),
    embedding vector(1536),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_jobs_user ON jobs(user_id);

CREATE TABLE job_requirements (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_id UUID NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    requirement_type VARCHAR(20) NOT NULL, -- RESPONSIBILITY, KEYWORD
    description TEXT NOT NULL
);
CREATE INDEX idx_job_requirements_job ON job_requirements(job_id);

CREATE TABLE job_skills (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_id UUID NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    skill_id UUID NOT NULL REFERENCES skills(id),
    importance VARCHAR(20) NOT NULL, -- REQUIRED, PREFERRED
    UNIQUE(job_id, skill_id)
);
CREATE INDEX idx_job_skills_job ON job_skills(job_id);

-- ==================== MATCH ANALYSIS ====================
CREATE TABLE match_analyses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    resume_id UUID NOT NULL REFERENCES resumes(id) ON DELETE CASCADE,
    job_id UUID NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    overall_score NUMERIC(5,2) NOT NULL,
    semantic_similarity_score NUMERIC(5,2) NOT NULL,
    required_skill_score NUMERIC(5,2) NOT NULL,
    preferred_skill_score NUMERIC(5,2) NOT NULL,
    experience_score NUMERIC(5,2) NOT NULL,
    matching_skills JSONB NOT NULL DEFAULT '[]',
    missing_required_skills JSONB NOT NULL DEFAULT '[]',
    missing_preferred_skills JSONB NOT NULL DEFAULT '[]',
    experience_gap_notes JSONB NOT NULL DEFAULT '[]',
    recommendations JSONB NOT NULL DEFAULT '[]',
    explanation TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_match_analyses_user ON match_analyses(user_id);
CREATE INDEX idx_match_analyses_job ON match_analyses(job_id);

-- ==================== KNOWLEDGE BASE (RAG) ====================
CREATE TABLE knowledge_documents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    title VARCHAR(255) NOT NULL,
    topic VARCHAR(80) NOT NULL,
    source VARCHAR(255) DEFAULT 'seed',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE knowledge_chunks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    document_id UUID NOT NULL REFERENCES knowledge_documents(id) ON DELETE CASCADE,
    content TEXT NOT NULL,
    content_hash VARCHAR(64) NOT NULL UNIQUE,
    topic VARCHAR(80) NOT NULL,
    difficulty VARCHAR(20) NOT NULL, -- EASY, MEDIUM, HARD
    technology VARCHAR(80),
    question_type VARCHAR(30) NOT NULL, -- DSA, SYSTEM_DESIGN, BEHAVIORAL, TECHNICAL, CS_FUNDAMENTALS
    ideal_answer_notes TEXT,
    embedding vector(1536),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_knowledge_chunks_topic ON knowledge_chunks(topic);
CREATE INDEX idx_knowledge_chunks_type ON knowledge_chunks(question_type);
CREATE INDEX idx_knowledge_chunks_difficulty ON knowledge_chunks(difficulty);
CREATE INDEX idx_knowledge_chunks_embedding ON knowledge_chunks USING hnsw (embedding vector_cosine_ops);

-- ==================== INTERVIEWS ====================
CREATE TABLE interview_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    job_id UUID REFERENCES jobs(id) ON DELETE SET NULL,
    resume_id UUID REFERENCES resumes(id) ON DELETE SET NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS', -- IN_PROGRESS, COMPLETED, ABANDONED
    current_difficulty VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    current_topic VARCHAR(80),
    max_questions INTEGER NOT NULL DEFAULT 8,
    started_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    completed_at TIMESTAMPTZ
);
CREATE INDEX idx_interview_sessions_user ON interview_sessions(user_id);

CREATE TABLE interview_questions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES interview_sessions(id) ON DELETE CASCADE,
    knowledge_chunk_id UUID REFERENCES knowledge_chunks(id) ON DELETE SET NULL,
    sequence_number INTEGER NOT NULL,
    question_text TEXT NOT NULL,
    topic VARCHAR(80),
    difficulty VARCHAR(20) NOT NULL,
    question_type VARCHAR(30) NOT NULL,
    asked_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(session_id, sequence_number)
);
CREATE INDEX idx_interview_questions_session ON interview_questions(session_id);

CREATE TABLE interview_answers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    question_id UUID NOT NULL REFERENCES interview_questions(id) ON DELETE CASCADE,
    answer_text TEXT NOT NULL,
    submitted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(question_id)
);

CREATE TABLE interview_feedback (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    answer_id UUID NOT NULL REFERENCES interview_answers(id) ON DELETE CASCADE,
    correctness_score NUMERIC(5,2) NOT NULL,
    technical_depth_score NUMERIC(5,2) NOT NULL,
    clarity_score NUMERIC(5,2) NOT NULL,
    completeness_score NUMERIC(5,2) NOT NULL,
    missing_concepts JSONB NOT NULL DEFAULT '[]',
    feedback_text TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(answer_id)
);

CREATE TABLE interview_session_reports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL UNIQUE REFERENCES interview_sessions(id) ON DELETE CASCADE,
    overall_score NUMERIC(5,2) NOT NULL,
    technical_score NUMERIC(5,2) NOT NULL,
    communication_score NUMERIC(5,2) NOT NULL,
    problem_solving_score NUMERIC(5,2) NOT NULL,
    topic_breakdown JSONB NOT NULL DEFAULT '[]',
    strengths JSONB NOT NULL DEFAULT '[]',
    weaknesses JSONB NOT NULL DEFAULT '[]',
    recommended_topics JSONB NOT NULL DEFAULT '[]',
    preparation_plan JSONB NOT NULL DEFAULT '[]',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
