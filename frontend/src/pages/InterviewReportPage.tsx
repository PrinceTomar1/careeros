import { useEffect, useState } from "react";
import { useParams } from "react-router-dom";
import { RadarChart, PolarGrid, PolarAngleAxis, PolarRadiusAxis, Radar, ResponsiveContainer } from "recharts";
import { interviewApi } from "../api/endpoints";
import { extractErrorMessage } from "../api/client";
import type { InterviewReportResponse } from "../api/types";
import { Badge, Card, ErrorBanner, ScoreRing, Skeleton } from "../components/ui";

export function InterviewReportPage() {
  const { sessionId } = useParams<{ sessionId: string }>();
  const [report, setReport] = useState<InterviewReportResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!sessionId) return;
    interviewApi
      .getReport(sessionId)
      .then(setReport)
      .catch((err) => setError(extractErrorMessage(err)))
      .finally(() => setLoading(false));
  }, [sessionId]);

  if (loading) return <Skeleton className="h-96" />;
  if (error) return <ErrorBanner message={error} />;
  if (!report) return null;

  const radarData = report.topicBreakdown.map((t) => ({ topic: t.topic, score: t.score }));

  return (
    <div className="max-w-4xl mx-auto space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Interview Report</h1>
        <p className="text-sm text-slate-500 mt-1">Here's how you performed, topic by topic.</p>
      </div>

      <Card>
        <div className="flex flex-wrap items-center gap-8">
          <ScoreRing score={report.overallScore} size={120} label="Overall" />
          <div className="grid basis-64 grow grid-cols-1 gap-3 sm:grid-cols-3 sm:gap-6">
            <ScoreStat label="Technical" value={report.technicalScore} />
            <ScoreStat label="Communication" value={report.communicationScore} />
            <ScoreStat label="Problem solving" value={report.problemSolvingScore} />
          </div>
        </div>
      </Card>

      {radarData.length > 0 && (
        <Card>
          <h2 className="text-sm font-semibold text-slate-800 mb-2">Topic breakdown</h2>
          <ResponsiveContainer width="100%" height={280}>
            <RadarChart data={radarData}>
              <PolarGrid stroke="#e2e8f0" />
              <PolarAngleAxis dataKey="topic" tick={{ fontSize: 11 }} />
              <PolarRadiusAxis domain={[0, 100]} tick={{ fontSize: 10 }} />
              <Radar dataKey="score" stroke="#6366f1" fill="#6366f1" fillOpacity={0.35} />
            </RadarChart>
          </ResponsiveContainer>
        </Card>
      )}

      <div className="grid sm:grid-cols-2 gap-6">
        <Card>
          <h2 className="text-sm font-semibold text-slate-800 mb-3">Strengths</h2>
          {report.strengths.length === 0 ? (
            <p className="text-sm text-slate-400">Not enough signal yet.</p>
          ) : (
            <ul className="space-y-2">
              {report.strengths.map((s, i) => (
                <li key={i} className="text-sm text-slate-600 flex gap-2">
                  <span className="text-emerald-500">✓</span> {s}
                </li>
              ))}
            </ul>
          )}
        </Card>
        <Card>
          <h2 className="text-sm font-semibold text-slate-800 mb-3">Weaknesses</h2>
          {report.weaknesses.length === 0 ? (
            <p className="text-sm text-slate-400">No major weaknesses flagged.</p>
          ) : (
            <ul className="space-y-2">
              {report.weaknesses.map((w, i) => (
                <li key={i} className="text-sm text-slate-600 flex gap-2">
                  <span className="text-amber-500">!</span> {w}
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>

      {report.recommendedTopics.length > 0 && (
        <Card>
          <h2 className="text-sm font-semibold text-slate-800 mb-3">Recommended topics</h2>
          <div className="flex flex-wrap gap-2">
            {report.recommendedTopics.map((t, i) => (
              <Badge key={i} tone="warning">{t}</Badge>
            ))}
          </div>
        </Card>
      )}

      {report.preparationPlan.length > 0 && (
        <Card>
          <h2 className="text-sm font-semibold text-slate-800 mb-3">Preparation plan</h2>
          <ol className="space-y-2 list-decimal list-inside text-sm text-slate-600">
            {report.preparationPlan.map((p, i) => (
              <li key={i}>{p}</li>
            ))}
          </ol>
        </Card>
      )}

      <Card>
        <h2 className="text-sm font-semibold text-slate-800 mb-4">Question by question</h2>
        <div className="space-y-4">
          {report.questions.map((q) => (
            <div key={q.sequenceNumber} className="border-b border-slate-100 pb-4 last:border-0 last:pb-0">
              <div className="flex items-center gap-2 mb-1">
                <Badge>{q.topic}</Badge>
                <Badge tone="neutral">{q.difficulty}</Badge>
                <span className="ml-auto text-sm font-semibold text-slate-700">{Math.round(q.correctnessScore)}/100</span>
              </div>
              <p className="text-sm font-medium text-slate-800">{q.questionText}</p>
              <p className="text-sm text-slate-500 mt-1 italic">"{q.answerText}"</p>
              <p className="text-sm text-slate-600 mt-1.5">{q.feedbackText}</p>
            </div>
          ))}
        </div>
      </Card>
    </div>
  );
}

function ScoreStat({ label, value }: { label: string; value: number }) {
  return (
    <div>
      <div className="text-xs text-slate-500">{label}</div>
      <div className="text-2xl font-bold text-slate-800">{Math.round(value)}</div>
    </div>
  );
}
