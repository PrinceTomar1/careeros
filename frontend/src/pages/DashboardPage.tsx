import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { dashboardApi } from "../api/endpoints";
import type { DashboardResponse } from "../api/types";
import { extractErrorMessage } from "../api/client";
import { Badge, Card, EmptyState, ErrorBanner, ScoreRing, Skeleton } from "../components/ui";
import { useAuth } from "../context/AuthContext";

export function DashboardPage() {
  const { user } = useAuth();
  const [data, setData] = useState<DashboardResponse | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    dashboardApi
      .get()
      .then(setData)
      .catch((err) => setError(extractErrorMessage(err)))
      .finally(() => setLoading(false));
  }, []);

  if (loading) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-8 w-64" />
        <div className="grid grid-cols-4 gap-4">
          {[...Array(4)].map((_, i) => (
            <Skeleton key={i} className="h-28" />
          ))}
        </div>
      </div>
    );
  }

  if (error) return <ErrorBanner message={error} />;
  if (!data) return null;

  const hasActivity = data.recentMatches.length > 0 || data.recentInterviews.length > 0;

  return (
    <div className="space-y-8">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Welcome back, {user?.fullName?.split(" ")[0]}</h1>
        <p className="text-sm text-slate-500 mt-1">Here's where your job search stands today.</p>
      </div>

      {!hasActivity && (
        <EmptyState
          title="Let's get your first analysis running"
          description="Upload your resume, then analyze a job description to see your match score and skill gaps."
          action={
            <Link to="/resume" className="text-sm font-semibold text-brand-600 hover:underline">
              Start with your resume →
            </Link>
          }
        />
      )}

      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        <Card className="flex items-center gap-4">
          <ScoreRing score={data.latestMatchScore ?? 0} size={72} />
          <div>
            <div className="text-xs text-slate-500 font-medium uppercase tracking-wide">Latest match</div>
            <div className="text-sm text-slate-400">{data.latestMatchScore != null ? "out of 100" : "No analyses yet"}</div>
          </div>
        </Card>
        <Card>
          <div className="text-xs text-slate-500 font-medium uppercase tracking-wide">Jobs analyzed</div>
          <div className="text-3xl font-bold text-slate-900 mt-2">{data.jobsAnalyzedCount}</div>
        </Card>
        <Card>
          <div className="text-xs text-slate-500 font-medium uppercase tracking-wide">Interviews completed</div>
          <div className="text-3xl font-bold text-slate-900 mt-2">{data.interviewsCompletedCount}</div>
        </Card>
        <Card>
          <div className="text-xs text-slate-500 font-medium uppercase tracking-wide">Avg. interview score</div>
          <div className="text-3xl font-bold text-slate-900 mt-2">
            {data.averageInterviewScore != null ? Math.round(data.averageInterviewScore) : "—"}
          </div>
        </Card>
      </div>

      {data.topSkillGaps.length > 0 && (
        <Card>
          <h2 className="text-sm font-semibold text-slate-800 mb-3">Most common skill gaps</h2>
          <div className="flex flex-wrap gap-2">
            {data.topSkillGaps.map((skill) => (
              <Badge key={skill} tone="warning">
                {skill}
              </Badge>
            ))}
          </div>
        </Card>
      )}

      {data.recentMatches.length > 0 && (
        <Card className="p-0 overflow-hidden">
          <h2 className="text-sm font-semibold text-slate-800 px-6 pt-6">Recent job matches</h2>
          <ResponsiveContainer width="100%" height={220}>
            <BarChart data={data.recentMatches.slice().reverse().map((m) => ({ name: m.jobTitle ?? "Untitled role", score: m.overallScore }))} margin={{ top: 20, right: 24, left: 0, bottom: 5 }}>
              <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#e2e8f0" />
              <XAxis dataKey="name" tick={{ fontSize: 11 }} interval={0} angle={-10} textAnchor="end" height={50} />
              <YAxis domain={[0, 100]} tick={{ fontSize: 11 }} />
              <Tooltip />
              <Bar dataKey="score" fill="#6366f1" radius={[6, 6, 0, 0]} />
            </BarChart>
          </ResponsiveContainer>
        </Card>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <Card>
          <h2 className="text-sm font-semibold text-slate-800 mb-4">Recent job analyses</h2>
          {data.recentMatches.length === 0 ? (
            <p className="text-sm text-slate-400">No job matches yet.</p>
          ) : (
            <ul className="space-y-3">
              {data.recentMatches.map((m) => (
                <li key={m.matchId} className="flex items-center justify-between gap-3">
                  <div>
                    <div className="text-sm font-medium text-slate-800">{m.jobTitle ?? "Untitled role"}</div>
                    <div className="text-xs text-slate-400">{m.jobCompany}</div>
                  </div>
                  <Badge tone={m.overallScore >= 75 ? "success" : m.overallScore >= 50 ? "warning" : "danger"}>
                    {Math.round(m.overallScore)}%
                  </Badge>
                </li>
              ))}
            </ul>
          )}
        </Card>
        <Card>
          <h2 className="text-sm font-semibold text-slate-800 mb-4">Recent interviews</h2>
          {data.recentInterviews.length === 0 ? (
            <p className="text-sm text-slate-400">No interviews yet.</p>
          ) : (
            <ul className="space-y-3">
              {data.recentInterviews.map((s) => (
                <li key={s.sessionId} className="flex items-center justify-between gap-3">
                  <div>
                    <div className="text-sm font-medium text-slate-800">{s.jobTitle ?? "Practice interview"}</div>
                    <div className="text-xs text-slate-400">{new Date(s.startedAt).toLocaleDateString()}</div>
                  </div>
                  <Badge tone={s.status === "COMPLETED" ? "success" : "neutral"}>
                    {s.overallScore != null ? `${Math.round(s.overallScore)}%` : s.status}
                  </Badge>
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>
    </div>
  );
}
