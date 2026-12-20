import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { App } from './App';

vi.mock('../pages/AiInsightsPage', () => ({ AiInsightsPage: () => <h1>AI Insights workspace</h1> }));

afterEach(() => { cleanup(); sessionStorage.clear(); });

describe('authenticated AI Insights navigation', () => {
  it('exposes the existing route and renders it for an authenticated shop owner', async () => {
    sessionStorage.setItem('smartstock.accessToken', 'owner-session');
    render(<MemoryRouter initialEntries={['/ai-insights']}><App /></MemoryRouter>);

    expect(screen.getByRole('navigation', { name: 'Main navigation' })
      .querySelector('a[href="/ai-insights"]')).not.toBeNull();
    expect(screen.getByRole('link', { name: 'AI Insights' })).toHaveAttribute('href', '/ai-insights');
    expect(await screen.findByRole('heading', { name: 'AI Insights workspace' })).toBeInTheDocument();
  });
});
