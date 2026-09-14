export interface AuthResponse {
  token: string;
  userId: string;
  email: string;
  fullName: string;
}

export interface EducationEntry {
  degree?: string;
  institution?: string;
  fieldOfStudy?: string;
  startYear?: string;
  endYear?: string;
  gpa?: string;
}

export interface ExperienceEntry {
  title?: string;
  company?: string;
  startDate?: string;
  endDate?: string;
  description?: string;
  technologies?: string[];
}

export interface ProjectEntry {
  name?: string;
  description?: string;
  technologies?: string[];
  url?: string;
}

export interface CertificationEntry {
  name?: string;
  issuer?: string;
  year?: string;
}

export interface CandidateSkillDto {
  name: string;
  category?: string;
  proficiency?: string;
  evidence?: string;
}

export interface ResumeResponse {
  id: string;
  candidateProfileId: string | null;
  originalFilename: string | null;
  rawText: string;
  status: string;
  createdAt: string;
  summary: string | null;
  education: EducationEntry[];
  experience: ExperienceEntry[];
  projects: ProjectEntry[];
  certifications: CertificationEntry[];
  achievements: string[];
  totalExperienceYears: number | null;
  skills: CandidateSkillDto[];
}

export interface JobSkillDto {
  name: string;
  importance: "REQUIRED" | "PREFERRED";
}

export interface JobResponse {
  id: string;
  title: string | null;
  company: string | null;
  rawDescription: string;
  minExperienceYears: number | null;
  maxExperienceYears: number | null;
  educationRequirement: string | null;
  skills: JobSkillDto[];
  responsibilities: string[];
  keywords: string[];
  createdAt: string;
}

export interface MatchAnalysisResponse {
  id: string;
  resumeId: string;
  jobId: string;
  jobTitle: string | null;
  jobCompany: string | null;
  overallScore: number;
  semanticSimilarityScore: number;
  requiredSkillScore: number;
  preferredSkillScore: number;
  experienceScore: number;
  matchingSkills: string[];
  missingRequiredSkills: string[];
  missingPreferredSkills: string[];
  experienceGapNotes: string[];
  recommendations: string[];
  explanation: string | null;
  createdAt: string;
}

export interface InterviewQuestionResponse {
  id: string;
  sequenceNumber: number;
  questionText: string;
  topic: string;
  difficulty: string;
  questionType: string;
  askedAt: string;
}

export interface InterviewSessionResponse {
  id: string;
  jobId: string;
  jobTitle: string | null;
  status: "IN_PROGRESS" | "COMPLETED" | "ABANDONED";
  currentDifficulty: string;
  currentTopic: string;
  maxQuestions: number;
  questionsAsked: number;
  startedAt: string;
  completedAt: string | null;
  currentQuestion: InterviewQuestionResponse | null;
}

export interface AnswerFeedbackResponse {
  correctnessScore: number;
  technicalDepthScore: number;
  clarityScore: number;
  completenessScore: number;
  missingConcepts: string[];
  feedbackText: string;
  sessionCompleted: boolean;
  nextQuestion: InterviewQuestionResponse | null;
}

export interface TopicScore {
  topic: string;
  score: number;
  questionsCount: number;
}

export interface QuestionAnswerFeedbackDto {
  sequenceNumber: number;
  questionText: string;
  topic: string;
  difficulty: string;
  answerText: string;
  correctnessScore: number;
  feedbackText: string;
}

export interface InterviewReportResponse {
  sessionId: string;
  overallScore: number;
  technicalScore: number;
  communicationScore: number;
  problemSolvingScore: number;
  topicBreakdown: TopicScore[];
  strengths: string[];
  weaknesses: string[];
  recommendedTopics: string[];
  preparationPlan: string[];
  questions: QuestionAnswerFeedbackDto[];
}

export interface DashboardResponse {
  latestMatchScore: number | null;
  jobsAnalyzedCount: number;
  interviewsCompletedCount: number;
  averageInterviewScore: number | null;
  topSkillGaps: string[];
  recentMatches: {
    matchId: string;
    jobId: string;
    jobTitle: string | null;
    jobCompany: string | null;
    overallScore: number;
    createdAt: string;
  }[];
  recentInterviews: {
    sessionId: string;
    jobTitle: string | null;
    status: string;
    overallScore: number | null;
    startedAt: string;
  }[];
}

export interface JobSearchResultDto {
  title: string | null;
  company: string | null;
  location: string | null;
  description: string | null;
  applyUrl: string | null;
  salaryMin: number | null;
  salaryMax: number | null;
  category: string | null;
  createdAt: string | null;
}

export interface ChatMessage {
  role: "user" | "assistant";
  content: string;
}

export interface ApiErrorBody {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  details: string[];
}
