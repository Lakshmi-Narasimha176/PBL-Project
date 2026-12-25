import React from 'react';
import ReactDOM from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { App } from './app/App';
import './styles.css';

// Firebase authorizes `localhost` by default for local development, but treats
// `127.0.0.1` as a different origin. Keep the local sign-in flow on the
// authorized hostname when the app was opened through the numeric loopback URL.
if (window.location.hostname === '127.0.0.1') {
  const localUrl = new URL(window.location.href);
  localUrl.hostname = 'localhost';
  window.location.replace(localUrl.toString());
}

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <BrowserRouter>
      <App />
    </BrowserRouter>
  </React.StrictMode>,
);
