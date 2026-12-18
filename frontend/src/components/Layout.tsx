import { NavLink, Outlet } from 'react-router-dom';
import { api } from '../api/client';
import { HexMark } from './HexMark';

const NAV = [
  { to: '/', number: '00', label: 'Dashboard', end: true },
  { to: '/calculate', number: '01', label: 'Calculation Studio', end: false },
  { to: '/ledger', number: '02', label: 'Accrual Ledger', end: false },
  { to: '/adjustments', number: '03', label: 'Adjustments', end: false },
  { to: '/postings', number: '04', label: 'Postings', end: false },
  { to: '/configuration', number: '05', label: 'Configuration', end: false },
  { to: '/audit', number: '06', label: 'Audit', end: false }
];

export function Layout() {
  return (
    <>
      <header className="masthead">
        <div className="brand">
          <HexMark size={32} />
          <div className="brand-text">
            <div className="brand-name">HSBC</div>
            <div className="brand-sub">Global Banking &amp; Markets</div>
          </div>
        </div>
        <div className="masthead-meta">
          <span>
            <span className="live-dot" />
            OBS Credit Interest Engine
          </span>
          <span>FRD v1.0 · 26 Golden Scenarios</span>
        </div>
      </header>

      <nav className="nav" aria-label="Primary">
        {NAV.map((item) => (
          <NavLink
            key={item.to}
            to={item.to}
            end={item.end}
            className={({ isActive }) => (isActive ? 'active' : '')}
          >
            <span className="nav-num">{item.number}</span>
            {item.label}
          </NavLink>
        ))}
      </nav>

      <main className="page">
        <Outlet />
      </main>

      <footer className="footer">
        <span>Open Banking System · Credit Interest Calculation Engine</span>
        <span>API endpoint {api.base}</span>
      </footer>
    </>
  );
}
