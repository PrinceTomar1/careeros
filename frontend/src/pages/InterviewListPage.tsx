import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import { interviewApi, jobApi } from "../api/endpoints";
import { extractErrorMessage } from "../api/client";
import type { InterviewSessionResponse, JobResponse } from "../api/types";
import { Badge, Button, Card, EmptyState, ErrorBanner, Skeleton } from "../components/ui";

export function InterviewListPage() {
  const navigate = useNavigate();
  const [sessions, setSessions] = useState<InterviewSessionResponse[]>([]);
  const [jobs, setJobs] = useState<JobResponse[]>([]);
  const [selectedJobId, setSelectedJobId] = useState<string>("");
  const [loading, setLoading] = useState(true);
  const [starting, setStarting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    Promise.all([interviewApi.list(), jobApi.list()])
      .then(([sessionList, jobList]) => {
        setSessions(sessionList);
        setJobs(jobList);
        if (jobList.length > 0) setSelectedJobId(jobList[0].id);
      })
      .catch((err) => setError(extractErrorMessage(err)))
      .finally(() => setLoading(false));
  }, []);

  async function handleStart() {
    if (!selectedJobId) return;
    setStarting(true);
    setError(null);
    try {
      const session = await interviewApi.start(selectedJobId, 8);
      navigate(`/interviews/${session.id}`);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setStarting(false);
    }
  }

  if (loading) return <Skeleton className="h-40" />;

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">AI Interviews</h1>
        <p className="text-sm text-slate-500 mt-1">Practice with an adaptive interviewer grounded in a real question bank.</p>
      </div>

      {error && <ErrorBanner message={error} />}

      {jobs.length === 0 ? (
        <EmptyState title="Analyze a job first" description="Interviews are tailored to a specific job — analyze one on the Job Analysis page first." />
      ) : (
        <Card>
          <h2 className="text-sm font-semibold text-slate-800 mb-3">Start a new interview</h2>
          <div className="flex flex-wrap gap-3">
            <select
              value={selectedJobId}
              onChange={(e) => setSelectedJobId(e.target.value)}
              className="min-w-0 flex-1 basis-56 rounded-lg border border-slate-300 px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-brand-500"
            >
              {jobs.map((job) => (
                <option key={job.id} value={job.id}>
                  {job.title || "Untitled role"} {job.company ? `— ${job.company}` : ""}
                </option>
              ))}
            </select>
            <Button onClick={handleStart} disabled={starting}>
              {starting ? "Starting…" : "Start interview"}
            </Button>
          </div>
        </Card>
      )}

      {sessions.length === 0 ? (
        <EmptyState title="No interviews yet" description="Start your first mock interview above." />
      ) : (
        <Card className="p-0 overflow-hidden">
          <h2 className="text-sm font-semibold text-slate-800 px-6 pt-5 pb-3">Past interviews</h2>
          <ul className="divide-y divide-slate-100">
            {sessions.map((s) => (
              <li key={s.id}>
                <button
                  onClick={() => navigate(s.status === "COMPLETED" ? `/interviews/${s.id}/report` : `/interviews/${s.id}`)}
                  className="w-full flex items-center justify-between gap-3 px-6 py-4 hover:bg-slate-50 transition-colors text-left"
                >
                  <div>
                    <div className="text-sm font-medium text-slate-800">{s.jobTitle || "Practice interview"}</div>
                    <div className="text-xs text-slate-400">
                      {new Date(s.startedAt).toLocaleString()} · {s.questionsAsked}/{s.maxQuestions} questions
                    </div>
                  </div>
                  <Badge tone={s.status === "COMPLETED" ? "success" : s.status === "IN_PROGRESS" ? "warning" : "neutral"}>
                    {s.status === "IN_PROGRESS" ? "Resume" : s.status}
                  </Badge>
                </button>
              </li>
            ))}
          </ul>
        </Card>
      )}
    </div>
  );
}
