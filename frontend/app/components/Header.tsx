import { Dropdown } from "react-bootstrap";
import { Link, NavLink, useNavigate } from "react-router";
import { useState } from "react";
import { logout } from "../services/auth-service";
import { useAuthStore } from "../stores/auth-store";

export default function Header() {
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [logoutError, setLogoutError] = useState<string | null>(null);
  const user = useAuthStore((state) => state.user);
  const clearSession = useAuthStore((state) => state.clearSession);
  const initials = user?.username.slice(0, 1).toLocaleUpperCase("en-US");

  async function handleLogout() {
    try {
      await logout();
    } catch (error) {
      setLogoutError(error instanceof Error ? error.message : "Could not log out.");
      return;
    }
    setLogoutError(null);
    clearSession();
    setOpen(false);
    await navigate("/");
  }

  return (
    <header className="site-header">
      <nav
        className="navbar navbar-expand-lg container-xl py-3"
        aria-label="Main navigation"
      >
        <Link className="brand-lockup" to="/" onClick={() => setOpen(false)}>
          <img className="brand-mark" src="/favicon.svg" alt="" />
          <span>
            BETSPHERE<span className="brand-period">.</span>
          </span>
        </Link>
        <button
          className="navbar-toggler"
          type="button"
          aria-label="Toggle navigation"
          aria-expanded={open}
          aria-controls="site-navigation"
          onClick={() => setOpen(!open)}
        >
          <span className="navbar-toggler-icon" />
        </button>
        <div id="site-navigation" className={`collapse navbar-collapse ${open ? "show" : ""}`}>
          <div className="navbar-nav mx-auto gap-lg-2">
            <NavLink className="nav-link" to="/" onClick={() => setOpen(false)}>
              Sports
            </NavLink>
            <NavLink className="nav-link" to="/matches" onClick={() => setOpen(false)}>
              Matches
            </NavLink>
            <NavLink className="nav-link" to="/history" onClick={() => setOpen(false)}>
              History
            </NavLink>
            {user?.roles.includes("ROLE_ADMIN") && (
              <Dropdown className="admin-navigation">
                <Dropdown.Toggle variant="link" className="nav-link" id="admin-navigation">Administration</Dropdown.Toggle>
                <Dropdown.Menu variant="dark">
                  <Dropdown.Item as={Link} to="/admin/matches" onClick={() => setOpen(false)}>Scores &amp; synchronization<small>Start, finish, correct and sync matches</small></Dropdown.Item>
                  <Dropdown.Item as={Link} to="/admin/imports" onClick={() => setOpen(false)}>Calendar imports<small>Import fixtures and connect teams</small></Dropdown.Item>
                  <Dropdown.Divider />
                  <Dropdown.Item as={Link} to="/admin" onClick={() => setOpen(false)}>Catalog &amp; users<small>Sports, competitions, teams and match records</small></Dropdown.Item>
                </Dropdown.Menu>
              </Dropdown>
            )}
          </div>
          <div className="header-account d-flex gap-3 align-items-center py-2 py-lg-0">
            {user ? (
              <>
                <span className="header-greeting">Hello, <strong>{user.username}</strong></span>
                <Link
                  className="header-avatar-link"
                  to="/profile"
                  onClick={() => setOpen(false)}
                  aria-label={`View profile of ${user.email}`}
                  title="My profile"
                >
                  <span className="header-avatar" aria-hidden="true">
                    {user.avatarUrl ? <img src={user.avatarUrl} alt="" /> : initials}
                  </span>
                </Link>
                <button className="header-logout" type="button" onClick={handleLogout}>
                    Sign Out
                </button>
                {logoutError && <p role="alert" className="mb-0 text-danger">{logoutError}</p>}
              </>
            ) : (
              <>
                <Link
                  className="btn btn-link text-decoration-none text-dark fw-semibold"
                  to="/login"
                  onClick={() => setOpen(false)}
                >
                  Sign In
                </Link>
                <Link className="btn btn-brand" to="/register" onClick={() => setOpen(false)}>
                  Register
                </Link>
              </>
            )}
          </div>
        </div>
      </nav>
    </header>
  );
}
