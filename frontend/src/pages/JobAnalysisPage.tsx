import { useEffect, useState } from "react";
import { SamplePicker } from "../components/SamplePicker";
import { SAMPLE_JOBS } from "../data/samples";
import { jobApi, matchApi, resumeApi } from "../api/endpoints";
import { extractErrorMessage } from "../api/client";
import type { JobResponse, JobSearchResultDto, MatchAnalysisResponse } from "../api/types";
import { Badge, Button, Card, EmptyState, ErrorBanner, ScoreRing, Skeleton } from "../components/ui";
import { JobSearchResults } from "../components/JobSearchResults";

export function JobAnalysisPage() {
  const [jobs, setJobs] = useState<JobResponse[]>([]);
  const [selectedJobId, setSelectedJobId] = useState<string | null>(null);
  const [match, setMatch] = useState<MatchAnalysisResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [matchError, setMatchError] = useState<string | null>(null);
  const [matching, setMatching] = useState(false);
  const [hasResume, setHasResume] = useState(true);

  const [title, setTitle] = useState("");
  const [company, setCompany] = useState("");
  const [description, setDescription] = useState("");
  const [analyzing, setAnalyzing] = useState(false);

  const [jobQuery, setJobQuery] = useState("");
  const [liveResults, setLiveResults] = useState<JobSearchResultDto[]>([]);
  const [liveLoading, setLiveLoading] = useState(false);
  const [liveError, setLiveError] = useState<string | null>(null);
  const [hasSearchedLive, setHasSearchedLive] = useState(false);

  async function runLiveSearch(query: string) {
    if (!query.trim()) return;
    setLiveLoading(true);
    setLiveError(null);
    setHasSearchedLive(true);
    try {
      setLiveResults(await jobApi.search(query));
    } catch (err) {
      setLiveError(extractErrorMessage(err));
    } finally {
      setLiveLoading(false);
    }
  }

  useEffect(() => {
    Promise.all([jobApi.list(), resumeApi.list()])
      .then(([jobList, resumes]) => {
        setJobs(jobList);
        setHasResume(resumes.length > 0);
        if (jobList.length > 0) selectJob(jobList[0].id);
      })
      .catch((err) => setError(extractErrorMessage(err)))
      .finally(() => setLoading(false));
  }, []);

  // Switching jobs discards the previous job's match result.
  function selectJob(jobId: string) {
    setSelectedJobId(jobId);
    setMatch(null);
    setMatchError(null);
  }

  async function handleAnalyze(e: React.FormEvent) {
    e.preventDefault();
    setAnalyzing(true);
    setError(null);
    try {
      const job = await jobApi.analyze(title, company, description);
      setJobs((prev) => [job, ...prev]);
      selectJob(job.id);
      setTitle("");
      setCompany("");
      setDescription("");
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setAnalyzing(false);
    }
  }

  async function handleMatch() {
    if (!selectedJobId) return;
    setMatching(true);
    setMatchError(null);
    try {
      const resumes = await resumeApi.list();
      if (resumes.length === 0) {
        setMatchError("Upload a resume first before running a match.");
        return;
      }
      const result = await matchApi.analyze(resumes[0].id, selectedJobId);
      setMatch(result);
    } catch (err) {
      setMatchError(extractErrorMessage(err));
    } finally {
      setMatching(false);
    }
  }

  const selectedJob = jobs.find((j) => j.id === selectedJobId) ?? null;

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Job Analysis</h1>
        <p className="text-sm text-slate-500 mt-1">Paste a job description to extract requirements and score your match.</p>
      </div>

      {error && <ErrorBanner message={error} />}
      {!hasResume && (
        <ErrorBanner message="You haven't added a resume yet — add one on the Resume page so match scoring works." />
      )}

      <Card>
        <h2 className="text-sm font-semibold text-slate-800 mb-3">Find real jobs to apply to</h2>
        <div className="flex gap-2 mb-4">
          <input
            value={jobQuery}
            onChange={(e) => setJobQuery(e.target.value)}
            onKeyDown={(e) => e.key === "Enter" && runLiveSearch(jobQuery)}
            placeholder="e.g. backend engineer, data analyst…"
            className="flex-1 rounded-lg border border-slate-300 px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-brand-500"
          />
          <Button onClick={() => runLiveSearch(jobQuery)} disabled={liveLoading || jobQuery.trim().length === 0}>
            Search
          </Button>
        </div>
        {hasSearchedLive && <JobSearchResults results={liveResults} loading={liveLoading} error={liveError} />}
      </Card>

      <Card>
        <h2 className="text-sm font-semibold text-slate-800 mb-3">Analyze a new job</h2>
        <form onSubmit={handleAnalyze} className="space-y-3">
          <SamplePicker
            label="Try a sample job:"
            samples={SAMPLE_JOBS}
            onPick={(job) => {
              setTitle(job.title);
              setCompany(job.company);
              setDescription(job.description);
            }}
          />
          <div className="grid sm:grid-cols-2 gap-3">
            <input
              placeholder="Job title (optional)"
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              className="rounded-lg border border-slate-300 px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-brand-500"
            />
            <input
              placeholder="Company (optional)"
              value={company}
              onChange={(e) => setCompany(e.target.value)}
              className="rounded-lg border border-slate-300 px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-brand-500"
            />
          </div>
          <textarea
            required
            placeholder="Paste the full job description here…"
            value={description}
            onChange={(e) => setDescription(e.target.value)}
            rows={6}
            className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-brand-500"
          />
          <Button type="submit" disabled={analyzing || description.trim().length < 50}>
            {analyzing ? "Analyzing…" : "Analyze job"}
          </Button>
        </form>
      </Card>

      {loading ? (
        <Skeleton className="h-40" />
      ) : jobs.length === 0 ? (
        <EmptyState title="No jobs analyzed yet" description="Paste a job description above to get started." />
      ) : (
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
          <Card className="lg:col-span-1 p-0 overflow-hidden">
            <h2 className="text-sm font-semibold text-slate-800 px-5 pt-5 pb-3">Analyzed jobs</h2>
            <ul className="divide-y divide-slate-100 max-h-[600px] overflow-y-auto">
              {jobs.map((job) => (
                <li key={job.id}>
                  <button
                    onClick={() => selectJob(job.id)}
                    className={`w-full text-left px-5 py-3 hover:bg-slate-50 transition-colors ${selectedJobId === job.id ? "bg-brand-50" : ""}`}
                  >
                    <div className="text-sm font-medium text-slate-800">{job.title || "Untitled role"}</div>
                    <div className="text-xs text-slate-400">{job.company}</div>
                  </button>
                </li>
              ))}
            </ul>
          </Card>

          <div className="lg:col-span-2 space-y-6">
            {selectedJob && (
              <>
                <Card>
                  <div className="flex items-start justify-between gap-3">
                    <div>
                      <h2 className="text-lg font-bold text-slate-900">{selectedJob.title || "Untitled role"}</h2>
                      <p className="text-sm text-slate-500">{selectedJob.company}</p>
                    </div>
                    <Button onClick={handleMatch} disabled={matching}>
                      {matching ? "Scoring…" : "Score match"}
                    </Button>
                  </div>
                  {(selectedJob.minExperienceYears || selectedJob.educationRequirement) && (
                    <p className="text-xs text-slate-400 mt-3">
                      {selectedJob.minExperienceYears != null && `${selectedJob.minExperienceYears}+ years experience`}
                      {selectedJob.educationRequirement && ` · ${selectedJob.educationRequirement}`}
                    </p>
                  )}
                </Card>

                {matchError && <ErrorBanner message={matchError} />}

                {match && (
                  <Card>
                    <div className="flex flex-wrap items-center gap-6 mb-6">
                      <ScoreRing score={match.overallScore} size={100} label="Overall match" />
                      <div className="grid basis-48 grow grid-cols-2 gap-4">
                        <MiniScore label="Skills (required)" value={match.requiredSkillScore} />
                        <MiniScore label="Skills (preferred)" value={match.preferredSkillScore} />
                        <MiniScore label="Semantic fit" value={match.semanticSimilarityScore} />
                        <MiniScore label="Experience" value={match.experienceScore} />
                      </div>
                    </div>

                    {match.explanation && <p className="text-sm text-slate-600 mb-4">{match.explanation}</p>}

                    <div className="grid sm:grid-cols-2 gap-4">
                      <div>
                        <h3 className="text-xs font-semibold text-slate-500 uppercase tracking-wide mb-2">Matching skills</h3>
                        <div className="flex flex-wrap gap-1.5">
                          {match.matchingSkills.length === 0 && <span className="text-sm text-slate-400">None yet</span>}
                          {match.matchingSkills.map((s, i) => (
                            <Badge key={i} tone="success">{s}</Badge>
                          ))}
                        </div>
                      </div>
                      <div>
                        <h3 className="text-xs font-semibold text-slate-500 uppercase tracking-wide mb-2">Missing required</h3>
                        <div className="flex flex-wrap gap-1.5">
                          {match.missingRequiredSkills.length === 0 && <span className="text-sm text-slate-400">None — great fit!</span>}
                          {match.missingRequiredSkills.map((s, i) => (
                            <Badge key={i} tone="danger">{s}</Badge>
                          ))}
                        </div>
                      </div>
                    </div>

                    {match.recommendations.length > 0 && (
                      <div className="mt-5">
                        <h3 className="text-xs font-semibold text-slate-500 uppercase tracking-wide mb-2">Recommended next steps</h3>
                        <ul className="list-disc list-inside space-y-1 text-sm text-slate-600">
                          {match.recommendations.map((r, i) => (
                            <li key={i}>{r}</li>
                          ))}
                        </ul>
                      </div>
                    )}
                  </Card>
                )}

                <Card>
                  <h3 className="text-sm font-semibold text-slate-800 mb-3">Required skills</h3>
                  <div className="flex flex-wrap gap-1.5 mb-4">
                    {selectedJob.skills.filter((s) => s.importance === "REQUIRED").map((s, i) => (
                      <Badge key={i}>{s.name}</Badge>
                    ))}
                  </div>
                  <h3 className="text-sm font-semibold text-slate-800 mb-3">Preferred skills</h3>
                  <div className="flex flex-wrap gap-1.5">
                    {selectedJob.skills.filter((s) => s.importance === "PREFERRED").map((s, i) => (
                      <Badge key={i} tone="neutral">{s.name}</Badge>
                    ))}
                  </div>
                </Card>

                {selectedJob.responsibilities.length > 0 && (
                  <Card>
                    <h3 className="text-sm font-semibold text-slate-800 mb-3">Responsibilities</h3>
                    <ul className="list-disc list-inside space-y-1 text-sm text-slate-600">
                      {selectedJob.responsibilities.map((r, i) => (
                        <li key={i}>{r}</li>
                      ))}
                    </ul>
                  </Card>
                )}
              </>
            )}
          </div>
        </div>
      )}
    </div>
  );
}

function MiniScore({ label, value }: { label: string; value: number }) {
  return (
    <div>
      <div className="text-xs text-slate-500">{label}</div>
      <div className="text-lg font-bold text-slate-800">{Math.round(value)}</div>
    </div>
  );
}
