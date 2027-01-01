import { useEffect, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import { interviewApi } from "../api/endpoints";
import { extractErrorMessage } from "../api/client";
import type { AnswerFeedbackResponse, InterviewQuestionResponse, InterviewSessionResponse } from "../api/types";
import { Badge, Button, Card, ErrorBanner, Skeleton, Spinner } from "../components/ui";

export function InterviewSessionPage() {
  const { sessionId } = useParams<{ sessionId: string }>();
  const navigate = useNavigate();
  const [session, setSession] = useState<InterviewSessionResponse | null>(null);
  const [question, setQuestion] = useState<InterviewQuestionResponse | null>(null);
  const [answer, setAnswer] = useState("");
  const [feedback, setFeedback] = useState<AnswerFeedbackResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!sessionId) return;
    interviewApi
      .get(sessionId)
      .then((s) => {
        setSession(s);
        setQuestion(s.currentQuestion);
        if (s.status === "COMPLETED") navigate(`/interviews/${sessionId}/report`, { replace: true });
      })
      .catch((err) => setError(extractErrorMessage(err)))
      .finally(() => setLoading(false));
  }, [sessionId, navigate]);

  async function handleSubmit() {
    if (!sessionId || !question || answer.trim().length === 0) return;
    setSubmitting(true);
    setError(null);
    try {
      const result = await interviewApi.submitAnswer(sessionId, question.id, answer);
      setFeedback(result);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  }

  function handleNext() {
    if (!feedback) return;
    if (feedback.sessionCompleted) {
      navigate(`/interviews/${sessionId}/report`);
      return;
    }
    setQuestion(feedback.nextQuestion);
    setFeedback(null);
    setAnswer("");
    if (session) {
      setSession({ ...session, questionsAsked: session.questionsAsked + 1 });
    }
  }

  if (loading) return <Skeleton className="h-80" />;
  if (error && !session) return <ErrorBanner message={error} />;
  if (!session || !question) return <ErrorBanner message="This interview could not be loaded." />;

  // questionsAsked includes the question on screen; it counts as done once its feedback is shown.
  const answered = session.questionsAsked - (feedback ? 0 : 1);
  const progress = Math.min(100, (answered / session.maxQuestions) * 100);

  return (
    <div className="max-w-3xl mx-auto space-y-6">
      <div>
        <div className="flex items-center justify-between mb-2">
          <h1 className="text-lg font-bold text-slate-900">{session.jobTitle || "Practice interview"}</h1>
          <span className="text-sm text-slate-500">
            Question {session.questionsAsked} of {session.maxQuestions}
          </span>
        </div>
        <div className="h-1.5 bg-slate-200 rounded-full overflow-hidden">
          <div className="h-full bg-brand-600 transition-all" style={{ width: `${progress}%` }} />
        </div>
      </div>

      {error && <ErrorBanner message={error} />}

      <Card>
        <div className="flex gap-2 mb-4">
          <Badge>{question.topic}</Badge>
          <Badge tone={question.difficulty === "HARD" ? "danger" : question.difficulty === "MEDIUM" ? "warning" : "success"}>
            {question.difficulty}
          </Badge>
        </div>
        <p className="text-base text-slate-800 leading-relaxed">{question.questionText}</p>
      </Card>

      {!feedback ? (
        <Card>
          <textarea
            value={answer}
            onChange={(e) => setAnswer(e.target.value)}
            rows={8}
            placeholder="Type your answer here…"
            disabled={submitting}
            className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-brand-500"
          />
          <div className="flex justify-end mt-3">
            <Button onClick={handleSubmit} disabled={submitting || answer.trim().length === 0}>
              {submitting ? (
                <>
                  <Spinner className="h-4 w-4 border-white/40 border-t-white" /> Evaluating…
                </>
              ) : (
                "Submit answer"
              )}
            </Button>
          </div>
        </Card>
      ) : (
        <Card>
          <h3 className="text-sm font-semibold text-slate-800 mb-3">Feedback</h3>
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 mb-4">
            <MiniScore label="Correctness" value={feedback.correctnessScore} />
            <MiniScore label="Depth" value={feedback.technicalDepthScore} />
            <MiniScore label="Clarity" value={feedback.clarityScore} />
            <MiniScore label="Completeness" value={feedback.completenessScore} />
          </div>
          <p className="text-sm text-slate-600">{feedback.feedbackText}</p>
          {feedback.missingConcepts.length > 0 && (
            <div className="mt-3">
              <h4 className="text-xs font-semibold text-slate-500 uppercase tracking-wide mb-1.5">Concepts to review</h4>
              <div className="flex flex-wrap gap-1.5">
                {feedback.missingConcepts.map((c, i) => (
                  <Badge key={i} tone="warning">{c}</Badge>
                ))}
              </div>
            </div>
          )}
          <div className="flex justify-end mt-5">
            <Button onClick={handleNext}>{feedback.sessionCompleted ? "View final report →" : "Next question →"}</Button>
          </div>
        </Card>
      )}
    </div>
  );
}

function MiniScore({ label, value }: { label: string; value: number }) {
  return (
    <div className="text-center bg-slate-50 rounded-lg py-2">
      <div className="text-lg font-bold text-slate-800">{Math.round(value)}</div>
      <div className="text-[11px] text-slate-500">{label}</div>
    </div>
  );
}
