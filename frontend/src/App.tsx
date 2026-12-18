import { Route, Routes } from 'react-router-dom';
import { Layout } from './components/Layout';
import { DashboardPage } from './pages/DashboardPage';
import { CalculatorPage } from './pages/CalculatorPage';
import { LedgerPage } from './pages/LedgerPage';
import { AdjustmentsPage } from './pages/AdjustmentsPage';
import { PostingsPage } from './pages/PostingsPage';
import { ConfigurationPage } from './pages/ConfigurationPage';
import { AuditPage } from './pages/AuditPage';

export default function App() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route index element={<DashboardPage />} />
        <Route path="calculate" element={<CalculatorPage />} />
        <Route path="ledger" element={<LedgerPage />} />
        <Route path="adjustments" element={<AdjustmentsPage />} />
        <Route path="postings" element={<PostingsPage />} />
        <Route path="configuration" element={<ConfigurationPage />} />
        <Route path="audit" element={<AuditPage />} />
      </Route>
    </Routes>
  );
}
