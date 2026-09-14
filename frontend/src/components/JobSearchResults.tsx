import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { jobApi } from "../api/endpoints";
import { extractErrorMessage } from "../api/client";
import type { JobSearchResultDto } from "../api/types";
import { Badge, Button, Card, ErrorBanner, Skeleton } from "./ui";

export function JobSearchResults({ results, loading, error }: { results: JobSearchResultDto[]; loading: boolean; error: string | null }) {
  const navigate = useNavigate();
  const [analyzingIndex, setAnalyzingIndex] = useState<number | null>(null);
  const [analyzeError, setAnalyzeError] = useState<string | null>(null);

  async function handleAnalyze(job: JobSearchResultDto, index: number) {
    setAnalyzingIndex(index);
    setAnalyzeError(null);
    try {
      const description = job.description && job.description.length >= 50
        ? job.description
        : `${job.title ?? "Role"} at ${job.company ?? "a company"}. ${job.description ?? ""}`;
      await jobApi.analyze(job.title ?? "", job.company ?? "", description);
      navigate("/jobs");
    } catch (err) {
      setAnalyzeError(extractErrorMessage(err));
    } finally {
      setAnalyzingIndex(null);
    }
  }

  if (loading) {
    return (
      <div className="space-y-3">
        <Skeleton className="h-24" />
        <Skeleton className="h-24" />
        <Skeleton className="h-24" />
      </div>
    );
  }

  if (error) return <ErrorBanner message={error} />;

  if (results.length === 0) {
    return <p className="text-sm text-slate-400">No live job listings found for this search right now.</p>;
  }

  return (
    <div className="space-y-3">
      {analyzeError && <ErrorBanner message={analyzeError} />}
      {results.map((job, i) => (
        <Card key={i} className="flex flex-col gap-2">
          <div className="flex items-start justify-between gap-4">
            <div>
              <div className="text-sm font-semibold text-slate-800">{job.title ?? "Untitled role"}</div>
              <div className="text-xs text-slate-500">
                {job.company ?? "Unknown company"}
                {job.location ? ` · ${job.location}` : ""}
              </div>
            </div>
            {job.category && <Badge tone="neutral">{job.category}</Badge>}
          </div>
          {(job.salaryMin || job.salaryMax) && (
            <div className="text-xs text-emerald-700 font-medium">
              {job.salaryMin && job.salaryMax
                ? `~${Math.round(job.salaryMin).toLocaleString()} – ${Math.round(job.salaryMax).toLocaleString()}`
                : `~${Math.round((job.salaryMin ?? job.salaryMax)!).toLocaleString()}`}
            </div>
          )}
          {job.description && <p className="text-sm text-slate-600 line-clamp-3">{job.description}</p>}
          <div className="flex gap-2 pt-1">
            {job.applyUrl && (
              <a href={job.applyUrl} target="_blank" rel="noopener noreferrer">
                <Button variant="secondary">Apply →</Button>
              </a>
            )}
            <Button onClick={() => handleAnalyze(job, i)} disabled={analyzingIndex === i}>
              {analyzingIndex === i ? "Analyzing…" : "Analyze my match"}
            </Button>
          </div>
        </Card>
      ))}
    </div>
  );
}
