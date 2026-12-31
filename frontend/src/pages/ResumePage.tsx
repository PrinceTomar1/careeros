import { useEffect, useRef, useState } from "react";
import { SamplePicker } from "../components/SamplePicker";
import { SAMPLE_RESUMES } from "../data/samples";
import { jobApi, resumeApi } from "../api/endpoints";
import { extractErrorMessage } from "../api/client";
import type { JobSearchResultDto, ResumeResponse } from "../api/types";
import { Badge, Button, Card, EmptyState, ErrorBanner, Skeleton } from "../components/ui";
import { JobSearchResults } from "../components/JobSearchResults";

export function ResumePage() {
  const [resume, setResume] = useState<ResumeResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [mode, setMode] = useState<"upload" | "paste">("upload");
  const [pasteText, setPasteText] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [editing, setEditing] = useState(false);
  const [summaryDraft, setSummaryDraft] = useState("");
  const fileInputRef = useRef<HTMLInputElement>(null);

  const [jobQuery, setJobQuery] = useState("");
  const [jobResults, setJobResults] = useState<JobSearchResultDto[]>([]);
  const [jobsLoading, setJobsLoading] = useState(false);
  const [jobsError, setJobsError] = useState<string | null>(null);
  const [hasSearchedJobs, setHasSearchedJobs] = useState(false);

  useEffect(() => {
    loadLatest();
  }, []);

  async function loadLatest() {
    setLoading(true);
    try {
      const resumes = await resumeApi.list();
      const latest = resumes[0] ?? null;
      setResume(latest);
      if (latest) runJobSearch();
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }

  async function runJobSearch(overrideQuery?: string) {
    setJobsLoading(true);
    setJobsError(null);
    setHasSearchedJobs(true);
    try {
      const query = overrideQuery ?? (await jobApi.suggestedQuery());
      setJobQuery(query);
      const results = await jobApi.search(query);
      setJobResults(results);
    } catch (err) {
      setJobsError(extractErrorMessage(err));
    } finally {
      setJobsLoading(false);
    }
  }

  async function handleUpload(file: File) {
    setSubmitting(true);
    setError(null);
    try {
      const result = await resumeApi.upload(file);
      setResume(result);
      runJobSearch();
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  }

  async function handlePaste() {
    setSubmitting(true);
    setError(null);
    try {
      const result = await resumeApi.paste(pasteText);
      setResume(result);
      setPasteText("");
      runJobSearch();
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  }

  async function saveSummary() {
    if (!resume) return;
    setSubmitting(true);
    try {
      const updated = await resumeApi.update(resume.id, { summary: summaryDraft });
      setResume(updated);
      setEditing(false);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  }

  if (loading) {
    return (
      <div className="space-y-4">
        <Skeleton className="h-8 w-48" />
        <Skeleton className="h-40" />
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Resume</h1>
        <p className="text-sm text-slate-500 mt-1">Upload or paste your resume so CareerOS can match it against jobs.</p>
      </div>

      {error && <ErrorBanner message={error} />}

      <Card>
        <div className="flex gap-2 mb-4">
          <button
            onClick={() => setMode("upload")}
            className={`px-3 py-1.5 text-sm font-medium rounded-lg ${mode === "upload" ? "bg-brand-100 text-brand-700" : "text-slate-500 hover:bg-slate-100"}`}
          >
            Upload PDF
          </button>
          <button
            onClick={() => setMode("paste")}
            className={`px-3 py-1.5 text-sm font-medium rounded-lg ${mode === "paste" ? "bg-brand-100 text-brand-700" : "text-slate-500 hover:bg-slate-100"}`}
          >
            Paste text
          </button>
        </div>
        <div className="mb-4">
          <SamplePicker
            label="No resume handy? Try a sample:"
            samples={SAMPLE_RESUMES}
            onPick={(sample) => {
              setMode("paste");
              setPasteText(sample.text);
            }}
          />
        </div>

        {mode === "upload" ? (
          <div
            className="border-2 border-dashed border-slate-300 rounded-lg py-10 text-center cursor-pointer hover:border-brand-400 transition-colors"
            onClick={() => fileInputRef.current?.click()}
            onDragOver={(e) => e.preventDefault()}
            onDrop={(e) => {
              e.preventDefault();
              const file = e.dataTransfer.files?.[0];
              if (file) handleUpload(file);
            }}
          >
            <input
              ref={fileInputRef}
              type="file"
              accept="application/pdf"
              className="hidden"
              onChange={(e) => {
                const file = e.target.files?.[0];
                if (file) handleUpload(file);
              }}
            />
            <p className="text-sm text-slate-600 font-medium">{submitting ? "Parsing your resume…" : "Click to upload or drag a PDF here"}</p>
            <p className="text-xs text-slate-400 mt-1">PDF only, up to 10MB</p>
          </div>
        ) : (
          <div className="space-y-3">
            <textarea
              value={pasteText}
              onChange={(e) => setPasteText(e.target.value)}
              rows={8}
              placeholder="Paste your resume text here…"
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-brand-500"
            />
            <Button onClick={handlePaste} disabled={submitting || pasteText.trim().length < 50}>
              {submitting ? "Analyzing…" : "Analyze resume"}
            </Button>
          </div>
        )}
      </Card>

      {!resume && !submitting && (
        <EmptyState title="No resume yet" description="Upload or paste your resume above to build your candidate profile." />
      )}

      {resume && (
        <div className="space-y-6">
          <Card>
            <div className="flex items-center justify-between gap-4 mb-3">
              <h2 className="text-sm font-semibold text-slate-800">Live jobs matching your resume</h2>
            </div>
            <div className="flex gap-2 mb-4">
              <input
                value={jobQuery}
                onChange={(e) => setJobQuery(e.target.value)}
                onKeyDown={(e) => e.key === "Enter" && runJobSearch(jobQuery)}
                placeholder="e.g. backend engineer, react developer…"
                className="flex-1 rounded-lg border border-slate-300 px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-brand-500"
              />
              <Button onClick={() => runJobSearch(jobQuery)} disabled={jobsLoading || jobQuery.trim().length === 0}>
                Search
              </Button>
            </div>
            {hasSearchedJobs && <JobSearchResults results={jobResults} loading={jobsLoading} error={jobsError} />}
          </Card>

          <Card>
            <div className="flex items-start justify-between gap-4">
              <div className="flex-1">
                <h2 className="text-sm font-semibold text-slate-800 mb-2">Summary</h2>
                {editing ? (
                  <div className="space-y-2">
                    <textarea
                      value={summaryDraft}
                      onChange={(e) => setSummaryDraft(e.target.value)}
                      rows={3}
                      className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-brand-500"
                    />
                    <div className="flex gap-2">
                      <Button onClick={saveSummary} disabled={submitting}>
                        Save
                      </Button>
                      <Button variant="secondary" onClick={() => setEditing(false)}>
                        Cancel
                      </Button>
                    </div>
                  </div>
                ) : (
                  <p className="text-sm text-slate-600">{resume.summary || "No summary extracted."}</p>
                )}
              </div>
              {!editing && (
                <Button
                  variant="ghost"
                  onClick={() => {
                    setSummaryDraft(resume.summary ?? "");
                    setEditing(true);
                  }}
                >
                  Edit
                </Button>
              )}
            </div>
            {resume.totalExperienceYears != null && (
              <p className="text-xs text-slate-400 mt-3">≈ {resume.totalExperienceYears} years of professional experience</p>
            )}
          </Card>

          <Card>
            <h2 className="text-sm font-semibold text-slate-800 mb-3">Skills ({resume.skills.length})</h2>
            {resume.skills.length === 0 ? (
              <p className="text-sm text-slate-400">No skills extracted.</p>
            ) : (
              <div className="flex flex-wrap gap-2">
                {resume.skills.map((s, i) => (
                  <Badge key={i}>{s.name}</Badge>
                ))}
              </div>
            )}
          </Card>

          <Card>
            <h2 className="text-sm font-semibold text-slate-800 mb-3">Experience</h2>
            {resume.experience.length === 0 ? (
              <p className="text-sm text-slate-400">
                No formal work experience listed — common for students. See Projects below instead.
              </p>
            ) : (
              <div className="space-y-4">
                {resume.experience.map((exp, i) => (
                  <div key={i} className="border-l-2 border-brand-200 pl-4">
                    <div className="text-sm font-semibold text-slate-800">{exp.title} · {exp.company}</div>
                    <div className="text-xs text-slate-400">{exp.startDate} – {exp.endDate || "Present"}</div>
                    <p className="text-sm text-slate-600 mt-1">{exp.description}</p>
                  </div>
                ))}
              </div>
            )}
          </Card>

          <Card>
            <h2 className="text-sm font-semibold text-slate-800 mb-3">Projects</h2>
            {resume.projects.length === 0 ? (
              <p className="text-sm text-slate-400">No projects extracted.</p>
            ) : (
              <div className="grid sm:grid-cols-2 gap-4">
                {resume.projects.map((p, i) => (
                  <div key={i} className="border border-slate-200 rounded-lg p-3">
                    <div className="text-sm font-semibold text-slate-800">{p.name}</div>
                    <p className="text-sm text-slate-600 mt-1">{p.description}</p>
                    {p.technologies && p.technologies.length > 0 && (
                      <div className="flex flex-wrap gap-1 mt-2">
                        {p.technologies.map((t, j) => (
                          <Badge key={j} tone="neutral">
                            {t}
                          </Badge>
                        ))}
                      </div>
                    )}
                  </div>
                ))}
              </div>
            )}
          </Card>

          <Card>
            <h2 className="text-sm font-semibold text-slate-800 mb-3">Education</h2>
            {resume.education.length === 0 ? (
              <p className="text-sm text-slate-400">No education extracted.</p>
            ) : (
              <div className="space-y-2">
                {resume.education.map((ed, i) => (
                  <div key={i} className="text-sm">
                    <span className="font-medium text-slate-800">{ed.degree}</span>
                    {ed.fieldOfStudy && <span className="text-slate-600"> in {ed.fieldOfStudy}</span>}
                    <span className="text-slate-400"> · {ed.institution} · {ed.startYear}–{ed.endYear}</span>
                  </div>
                ))}
              </div>
            )}
          </Card>
        </div>
      )}
    </div>
  );
}
