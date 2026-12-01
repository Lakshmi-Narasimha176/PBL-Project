import { Link, Route, Routes } from 'react-router-dom';
import { HomePage } from '../pages/HomePage';

export function App() {
  return (
    <div className="app-shell">
      <header className="topbar">
        <Link className="brand" to="/" aria-label="SmartStock home">
          <span className="brand-mark" aria-hidden="true">S</span>
          <span>SmartStock <span className="brand-version">2.0</span></span>
        </Link>
        <span className="foundation-label">Project foundation</span>
      </header>
      <main>
        <Routes>
          <Route path="/" element={<HomePage />} />
          <Route path="*" element={<HomePage />} />
        </Routes>
      </main>
      <footer>Shop operations stay private and shop-scoped.</footer>
    </div>
  );
}
