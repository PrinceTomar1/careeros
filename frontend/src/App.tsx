import { Navigate, Route, Routes } from "react-router-dom";
import { useAuth } from "./context/AuthContext";
import { ProtectedRoute } from "./components/ProtectedRoute";
import { Layout } from "./components/Layout";
import { LoginPage } from "./pages/LoginPage";
import { RegisterPage } from "./pages/RegisterPage";
import { DashboardPage } from "./pages/DashboardPage";
import { ResumePage } from "./pages/ResumePage";
import { JobAnalysisPage } from "./pages/JobAnalysisPage";
import { InterviewListPage } from "./pages/InterviewListPage";
import { InterviewSessionPage } from "./pages/InterviewSessionPage";
import { InterviewReportPage } from "./pages/InterviewReportPage";

function App() {
  const { user, loading } = useAuth();

  if (loading) return null;

  return (
    <Routes>
      <Route path="/login" element={user ? <Navigate to="/dashboard" replace /> : <LoginPage />} />
      <Route path="/register" element={user ? <Navigate to="/dashboard" replace /> : <RegisterPage />} />

      <Route
        path="/dashboard"
        element={
          <ProtectedRoute>
            <Layout>
              <DashboardPage />
            </Layout>
          </ProtectedRoute>
        }
      />
      <Route
        path="/resume"
        element={
          <ProtectedRoute>
            <Layout>
              <ResumePage />
            </Layout>
          </ProtectedRoute>
        }
      />
      <Route
        path="/jobs"
        element={
          <ProtectedRoute>
            <Layout>
              <JobAnalysisPage />
            </Layout>
          </ProtectedRoute>
        }
      />
      <Route
        path="/interviews"
        element={
          <ProtectedRoute>
            <Layout>
              <InterviewListPage />
            </Layout>
          </ProtectedRoute>
        }
      />
      <Route
        path="/interviews/:sessionId"
        element={
          <ProtectedRoute>
            <Layout>
              <InterviewSessionPage />
            </Layout>
          </ProtectedRoute>
        }
      />
      <Route
        path="/interviews/:sessionId/report"
        element={
          <ProtectedRoute>
            <Layout>
              <InterviewReportPage />
            </Layout>
          </ProtectedRoute>
        }
      />

      <Route path="/" element={<Navigate to={user ? "/dashboard" : "/login"} replace />} />
      <Route path="*" element={<Navigate to={user ? "/dashboard" : "/login"} replace />} />
    </Routes>
  );
}

export default App;
