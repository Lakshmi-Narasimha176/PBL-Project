import { Link, Route, Routes, useNavigate } from 'react-router-dom';
import { lazy, Suspense, useEffect, useState } from 'react';
import { AuthPage } from '../pages/AuthPage';
import { HomePage } from '../pages/HomePage';

const PurchasesPage = lazy(() => import('../pages/PurchasesPage').then(({ PurchasesPage }) => ({ default: PurchasesPage })));
const SuppliersPage = lazy(() => import('../pages/SuppliersPage').then(({ SuppliersPage }) => ({ default: SuppliersPage })));
const NotificationsPage = lazy(() => import('../pages/NotificationsPage').then(({ NotificationsPage }) => ({ default: NotificationsPage })));
const SettingsPage = lazy(() => import('../pages/SettingsPage').then(({ SettingsPage }) => ({ default: SettingsPage })));
const ReportsPage = lazy(() => import('../pages/ReportsPage').then(({ ReportsPage }) => ({ default: ReportsPage })));
const FestivalsPage = lazy(() => import('../pages/FestivalsPage').then(({ FestivalsPage }) => ({ default: FestivalsPage })));
const MarketPricesPage = lazy(() => import('../pages/MarketPricesPage').then(({ MarketPricesPage }) => ({ default: MarketPricesPage })));
const ProductsPage = lazy(() => import('../pages/ProductsPage').then(({ ProductsPage }) => ({ default: ProductsPage })));
const SalesPage = lazy(() => import('../pages/SalesPage').then(({ SalesPage }) => ({ default: SalesPage })));
const AiInsightsPage = lazy(() => import('../pages/AiInsightsPage').then(({ AiInsightsPage }) => ({ default: AiInsightsPage })));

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
    const handleProfileUpdated = () => {
      setShopName(sessionStorage.getItem('smartstock.shopName') ?? '');
    };
    window.addEventListener('smartstock:unauthorized', handleUnauthorized);
    window.addEventListener('smartstock:profile-updated', handleProfileUpdated);
    return () => {
      window.removeEventListener('smartstock:unauthorized', handleUnauthorized);
      window.removeEventListener('smartstock:profile-updated', handleProfileUpdated);
    };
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
            <Link to="/products">Products</Link>
            <Link to="/sales">Sales</Link>
            <Link to="/ai-insights">AI Insights</Link>
            <Link to="/purchases">Purchases</Link>
            <Link to="/suppliers">Suppliers</Link>
            <Link to="/reports">Reports</Link>
            <Link to="/festivals">Festivals</Link>
            <Link to="/market-prices">Market prices</Link>
            <Link to="/notifications">Notifications</Link>
            <Link to="/settings">Settings</Link>
            <span className="shop-name">{shopName}</span>
            <button type="button" className="text-button" onClick={signOut}>Sign out</button>
          </nav>
        ) : <span className="foundation-label">Retail operations</span>}
      </header>
      <main className={token ? 'main-content' : 'auth-content'}>
        {token ? (
          <Suspense fallback={<div className="loading-panel">Loading workspace…</div>}>
            <Routes>
              <Route path="/" element={<HomePage />} />
              <Route path="/products" element={<ProductsPage />} />
              <Route path="/sales" element={<SalesPage />} />
              <Route path="/ai-insights" element={<AiInsightsPage />} />
              <Route path="/purchases" element={<PurchasesPage />} />
              <Route path="/purchases/:purchaseId" element={<PurchasesPage />} />
              <Route path="/suppliers" element={<SuppliersPage />} />
              <Route path="/reports" element={<ReportsPage />} />
              <Route path="/festivals" element={<FestivalsPage />} />
              <Route path="/market-prices" element={<MarketPricesPage />} />
              <Route path="/notifications" element={<NotificationsPage />} />
              <Route path="/settings" element={<SettingsPage />} />
              <Route path="*" element={<HomePage />} />
            </Routes>
          </Suspense>
        ) : <AuthPage onAuthenticated={onAuthenticated} />}
      </main>
      <footer>Shop operations stay private and shop-scoped.</footer>
    </div>
  );
}
