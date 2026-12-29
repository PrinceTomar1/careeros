import { lazy, Suspense, type ComponentType, type ReactNode } from "react";
import { Navigate, Route, Routes } from "react-router-dom";
import { useAuth } from "./context/AuthContext";
import { ProtectedRoute } from "./components/ProtectedRoute";
import { Layout } from "./components/Layout";
import { ServerWakeBanner } from "./components/ServerWakeBanner";

// Each page is its own chunk, so the login screen doesn't download recharts and every other
// page up front. Pages use named exports, hence the small adapter.
function page<K extends string>(load: () => Promise<Record<K, ComponentType>>, name: K) {
  return lazy(() => load().then((m) => ({ default: m[name] })));
}

const LoginPage = page(() => import("./pages/LoginPage"), "LoginPage");
const RegisterPage = page(() => import("./pages/RegisterPage"), "RegisterPage");
const DashboardPage = page(() => import("./pages/DashboardPage"), "DashboardPage");
const ResumePage = page(() => import("./pages/ResumePage"), "ResumePage");
const JobAnalysisPage = page(() => import("./pages/JobAnalysisPage"), "JobAnalysisPage");
const InterviewListPage = page(() => import("./pages/InterviewListPage"), "InterviewListPage");
const InterviewSessionPage = page(() => import("./pages/InterviewSessionPage"), "InterviewSessionPage");
const InterviewReportPage = page(() => import("./pages/InterviewReportPage"), "InterviewReportPage");

function PageFallback() {
  return (
    <div className="flex min-h-[40vh] items-center justify-center text-sm text-slate-500" role="status">
      Loading…
    </div>
  );
}

function Protected({ children }: { children: ReactNode }) {
  return (
    <ProtectedRoute>
      <Layout>
        <Suspense fallback={<PageFallback />}>{children}</Suspense>
      </Layout>
    </ProtectedRoute>
  );
}

function App() {
  const { user, loading } = useAuth();

  if (loading) return null;

  return (
    <>
      <ServerWakeBanner />
      <Suspense fallback={<PageFallback />}>
        <Routes>
          <Route path="/login" element={user ? <Navigate to="/dashboard" replace /> : <LoginPage />} />
          <Route path="/register" element={user ? <Navigate to="/dashboard" replace /> : <RegisterPage />} />

          <Route path="/dashboard" element={<Protected><DashboardPage /></Protected>} />
          <Route path="/resume" element={<Protected><ResumePage /></Protected>} />
          <Route path="/jobs" element={<Protected><JobAnalysisPage /></Protected>} />
          <Route path="/interviews" element={<Protected><InterviewListPage /></Protected>} />
          <Route path="/interviews/:sessionId" element={<Protected><InterviewSessionPage /></Protected>} />
          <Route path="/interviews/:sessionId/report" element={<Protected><InterviewReportPage /></Protected>} />

          <Route path="/" element={<Navigate to={user ? "/dashboard" : "/login"} replace />} />
          <Route path="*" element={<Navigate to={user ? "/dashboard" : "/login"} replace />} />
        </Routes>
      </Suspense>
    </>
  );
}

export default App;
