import { useEffect, useState } from 'react';
import { getBackendHealth } from '../api/client';

export function HomePage() {
  const [backendStatus, setBackendStatus] = useState('Checking');

  useEffect(() => {
    const controller = new AbortController();
    getBackendHealth(controller.signal)
      .then((result) => setBackendStatus(result.status === 'ok' ? 'Connected' : 'Unavailable'))
      .catch(() => setBackendStatus('Unavailable'));
    return () => controller.abort();
  }, []);

  return (
    <section className="welcome-card" aria-labelledby="welcome-heading">
      <p className="eyebrow">A clear view of your shop</p>
      <h1 id="welcome-heading">Smart stock starts here.</h1>
      <p className="intro">
        The foundation is in place for a simple, reliable retail inventory workspace.
      </p>
      <div className="status-row" aria-live="polite">
        <span className={`status-dot ${backendStatus === 'Connected' ? 'is-online' : ''}`} />
        <span>Backend: {backendStatus}</span>
      </div>
      <p className="note">Inventory and billing workflows will be added in a later step.</p>
    </section>
  );
}
