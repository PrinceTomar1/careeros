import { useEffect, useState, type ReactNode } from "react";
import { NavLink, useNavigate } from "react-router-dom";
import { useAuth } from "../context/AuthContext";
import { ChatWidget } from "./ChatWidget";
import clsx from "clsx";

const NAV_ITEMS = [
  { to: "/dashboard", label: "Dashboard", icon: "📊" },
  { to: "/resume", label: "Resume", icon: "📄" },
  { to: "/jobs", label: "Job Analysis", icon: "🎯" },
  { to: "/interviews", label: "AI Interviews", icon: "🎙️" },
];

/**
 * The app frame: the menu beside the page. Below Tailwind's `md` width (phones) the menu would
 * leave the page a 134px strip, so there it slides in over the page from a menu button.
 */
export function Layout({ children }: { children: ReactNode }) {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [menuOpen, setMenuOpen] = useState(false);

  useEffect(() => {
    if (!menuOpen) return;
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key === "Escape") setMenuOpen(false);
    };
    window.addEventListener("keydown", closeOnEscape);
    return () => window.removeEventListener("keydown", closeOnEscape);
  }, [menuOpen]);

  return (
    <div className="flex min-h-screen flex-col bg-slate-50 md:flex-row">
      <header className="sticky top-0 z-20 flex items-center gap-2 border-b border-slate-200 bg-white px-3 py-2 md:hidden">
        <button
          type="button"
          aria-label="Open menu"
          aria-expanded={menuOpen}
          onClick={() => setMenuOpen(true)}
          className="rounded-md px-2.5 py-1 text-xl leading-7 text-slate-600 hover:bg-slate-100"
        >
          ☰
        </button>
        <span className="text-lg font-bold tracking-tight text-brand-700">CareerOS</span>
      </header>

      {menuOpen && (
        <button
          type="button"
          aria-label="Close menu"
          onClick={() => setMenuOpen(false)}
          className="fixed inset-0 z-40 bg-slate-900/40 md:hidden"
        />
      )}
      {/* invisible, not only off-screen, while closed: its links must not take keyboard focus. */}
      <aside
        className={clsx(
          "fixed inset-y-0 left-0 z-50 flex w-64 shrink-0 flex-col border-r border-slate-200 bg-white transition-transform",
          "md:visible md:static md:z-auto md:translate-x-0",
          menuOpen ? "translate-x-0" : "invisible -translate-x-full"
        )}
      >
        <div className="px-6 py-5 border-b border-slate-100">
          <span className="text-xl font-bold tracking-tight text-brand-700">CareerOS</span>
          <p className="text-xs text-slate-400 mt-0.5">AI Career Intelligence</p>
        </div>
        <nav className="flex-1 px-3 py-4 space-y-1">
          {NAV_ITEMS.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              onClick={() => setMenuOpen(false)}
              className={({ isActive }) =>
                clsx(
                  "flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm font-medium transition-colors",
                  isActive
                    ? "bg-brand-50 text-brand-700"
                    : "text-slate-600 hover:bg-slate-100 hover:text-slate-900"
                )
              }
            >
              <span aria-hidden>{item.icon}</span>
              {item.label}
            </NavLink>
          ))}
        </nav>
        <div className="px-4 py-4 border-t border-slate-100">
          <div className="text-sm font-medium text-slate-800 truncate">{user?.fullName}</div>
          <div className="text-xs text-slate-400 truncate mb-3">{user?.email}</div>
          <button
            onClick={() => {
              logout();
              navigate("/login");
            }}
            className="w-full text-sm text-left px-3 py-2 rounded-lg text-slate-500 hover:bg-slate-100 hover:text-slate-900 transition-colors"
          >
            Sign out
          </button>
        </div>
      </aside>
      <main className="min-w-0 flex-1 overflow-y-auto">
        {/* The extra bottom space on phones keeps the chat button off the last card. */}
        <div className="max-w-6xl mx-auto px-4 pt-6 pb-24 md:px-8 md:py-8">{children}</div>
      </main>
      <ChatWidget />
    </div>
  );
}
