import { apiClient } from "./client";
import type {
  AnswerFeedbackResponse,
  AuthResponse,
  ChatMessage,
  DashboardResponse,
  InterviewReportResponse,
  InterviewSessionResponse,
  JobResponse,
  JobSearchResultDto,
  MatchAnalysisResponse,
  ResumeResponse,
} from "./types";

export const authApi = {
  register: (email: string, password: string, fullName: string) =>
    apiClient.post<AuthResponse>("/auth/register", { email, password, fullName }).then((r) => r.data),
  login: (email: string, password: string) =>
    apiClient.post<AuthResponse>("/auth/login", { email, password }).then((r) => r.data),
};

export const resumeApi = {
  upload: (file: File) => {
    const form = new FormData();
    form.append("file", file);
    return apiClient
      .post<ResumeResponse>("/resumes/upload", form, { headers: { "Content-Type": "multipart/form-data" } })
      .then((r) => r.data);
  },
  paste: (text: string) => apiClient.post<ResumeResponse>("/resumes/paste", { text }).then((r) => r.data),
  list: () => apiClient.get<ResumeResponse[]>("/resumes").then((r) => r.data),
  get: (id: string) => apiClient.get<ResumeResponse>(`/resumes/${id}`).then((r) => r.data),
  update: (id: string, payload: Partial<ResumeResponse>) =>
    apiClient.put<ResumeResponse>(`/resumes/${id}`, payload).then((r) => r.data),
};

export const jobApi = {
  analyze: (title: string, company: string, description: string) =>
    apiClient.post<JobResponse>("/jobs/analyze", { title, company, description }).then((r) => r.data),
  list: () => apiClient.get<JobResponse[]>("/jobs").then((r) => r.data),
  get: (id: string) => apiClient.get<JobResponse>(`/jobs/${id}`).then((r) => r.data),
  search: (query: string, location?: string) =>
    apiClient
      .get<JobSearchResultDto[]>("/jobs/search", { params: { query, location } })
      .then((r) => r.data),
  suggestedQuery: () =>
    apiClient.get<{ query: string }>("/jobs/search/suggested-query").then((r) => r.data.query),
};

export const matchApi = {
  analyze: (resumeId: string, jobId: string) =>
    apiClient.post<MatchAnalysisResponse>("/matches/analyze", { resumeId, jobId }).then((r) => r.data),
  list: () => apiClient.get<MatchAnalysisResponse[]>("/matches").then((r) => r.data),
  get: (id: string) => apiClient.get<MatchAnalysisResponse>(`/matches/${id}`).then((r) => r.data),
};

export const interviewApi = {
  start: (jobId: string, maxQuestions?: number) =>
    apiClient.post<InterviewSessionResponse>("/interviews", { jobId, maxQuestions }).then((r) => r.data),
  list: () => apiClient.get<InterviewSessionResponse[]>("/interviews").then((r) => r.data),
  get: (sessionId: string) => apiClient.get<InterviewSessionResponse>(`/interviews/${sessionId}`).then((r) => r.data),
  submitAnswer: (sessionId: string, questionId: string, answerText: string) =>
    apiClient
      .post<AnswerFeedbackResponse>(`/interviews/${sessionId}/questions/${questionId}/answer`, { answerText })
      .then((r) => r.data),
  getReport: (sessionId: string) =>
    apiClient.get<InterviewReportResponse>(`/interviews/${sessionId}/report`).then((r) => r.data),
};

export const dashboardApi = {
  get: () => apiClient.get<DashboardResponse>("/dashboard").then((r) => r.data),
};

export const chatApi = {
  send: (message: string, history: ChatMessage[]) =>
    apiClient.post<{ reply: string }>("/chat", { message, history }).then((r) => r.data.reply),
};
