import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen } from '@testing-library/react';
import { HomePage } from './HomePage';

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe('HomePage', () => {
  it('shows the foundation screen and checks the backend through the API client', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: true,
      json: async () => ({ status: 'ok', service: 'backend' }),
    }));
    render(<HomePage />);
    expect(screen.getByRole('heading', { name: /smart stock starts here/i })).toBeInTheDocument();
    expect(await screen.findByText('Backend: Connected')).toBeInTheDocument();
    expect(fetch).toHaveBeenCalledWith('/api/v1/health', expect.any(Object));
  });
});
