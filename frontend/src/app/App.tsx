import { Link, Route, Routes, useNavigate } from 'react-router-dom';
import { useEffect, useState } from 'react';
import { AuthPage } from '../pages/AuthPage';
import { HomePage } from '../pages/HomePage';
import { PurchasesPage } from '../pages/PurchasesPage';
import { SuppliersPage } from '../pages/SuppliersPage';
import { NotificationsPage } from '../pages/NotificationsPage';
import { FestivalsPage } from '../pages/FestivalsPage';

export function App() {
  const [token, setToken] = useState(() => sessionStorage.getItem('smartstock.accessToken'));
  const [shopName, setShopName] = useState(() => sessionStorage.getItem('smartstock.shopName') ?? '');
  const navigate = useNavigate();

  useEffect(() => {
    const handleUnauthorized = () => {
      setToken(null);
      setShopName('');
      navigate('/');
    };
    window.addEventListener('smartstock:unauthorized', handleUnauthorized);
    return () => window.removeEventListener('smartstock:unauthorized', handleUnauthorized);
  }, [navigate]);

  function signOut() {
    sessionStorage.removeItem('smartstock.accessToken');
    sessionStorage.removeItem('smartstock.shopName');
    setToken(null);
    setShopName('');
    navigate('/');
  }

  function onAuthenticated(accessToken: string, name: string) {
    sessionStorage.setItem('smartstock.accessToken', accessToken);
    sessionStorage.setItem('smartstock.shopName', name);
    setToken(accessToken);
    setShopName(name);
    navigate('/');
  }

  return (
    <div className="app-shell">
      <header className="topbar">
        <Link className="brand" to="/" aria-label="SmartStock home">
          <span className="brand-mark" aria-hidden="true">S</span>
          <span>SmartStock <span className="brand-version">2.0</span></span>
        </Link>
        {token ? (
          <nav className="topnav" aria-label="Main navigation">
            <Link to="/">Dashboard</Link>
            <Link to="/purchases">Purchases</Link>
            <Link to="/suppliers">Suppliers</Link>
            <Link to="/notifications">Notifications</Link>
            <Link to="/festivals">Festivals</Link>
            <span className="shop-name">{shopName}</span>
            <button type="button" className="text-button" onClick={signOut}>Sign out</button>
          </nav>
        ) : <span className="foundation-label">Retail operations</span>}
      </header>
      <main className={token ? 'main-content' : 'auth-content'}>
        {token ? (
          <Routes>
            <Route path="/" element={<HomePage />} />
            <Route path="/purchases" element={<PurchasesPage />} />
            <Route path="/purchases/:purchaseId" element={<PurchasesPage />} />
            <Route path="/suppliers" element={<SuppliersPage />} />
            <Route path="/notifications" element={<NotificationsPage />} />
            <Route path="/festivals" element={<FestivalsPage />} />
            <Route path="*" element={<HomePage />} />
          </Routes>
        ) : <AuthPage onAuthenticated={onAuthenticated} />}
      </main>
      <footer>Shop operations stay private and shop-scoped.</footer>
    </div>
  );
}
