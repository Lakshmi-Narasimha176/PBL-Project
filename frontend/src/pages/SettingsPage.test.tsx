import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { SettingsPage } from './SettingsPage';

afterEach(() => {
  cleanup();
  sessionStorage.clear();
  vi.restoreAllMocks();
});

const profile = {
  ownerId: 10,
  ownerName: 'Owner Name',
  emailAddress: 'owner@example.test',
  shopId: 100,
  shopName: 'Corner Shop',
  phoneNumber: '9876543210',
  shopCategory: 'Grocery',
  fullAddress: '10 Market Road',
  city: 'Pune',
  state: 'Maharashtra',
  pinCode: '411001',
  marketArea: 'Pune Central',
  timezone: 'Asia/Kolkata',
};

describe('SettingsPage', () => {
  it('loads the persisted profile and saves edited fields through the authenticated API', async () => {
    sessionStorage.setItem('smartstock.accessToken', 'test-token');
    const fetchMock = vi.fn().mockImplementation((_input: RequestInfo | URL, init?: RequestInit) => {
      const saved = init?.method === 'PUT'
        ? { ...profile, shopName: 'Updated Corner Shop' }
        : profile;
      return Promise.resolve({ ok: true, status: 200, json: async () => saved });
    });
    vi.stubGlobal('fetch', fetchMock);

    render(<MemoryRouter><SettingsPage /></MemoryRouter>);

    const shopName = await screen.findByLabelText('Shop name') as HTMLInputElement;
    expect(shopName.value).toBe('Corner Shop');
    const initialRequest = fetchMock.mock.calls[0];
    expect(initialRequest[0]).toBe('/api/v1/shop-profile');
    expect((initialRequest[1]?.headers as Headers).get('Authorization')).toBe('Bearer test-token');

    fireEvent.change(shopName, { target: { value: 'Updated Corner Shop' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save shop profile' }));

    expect(await screen.findByText('Shop profile saved to your account.')).toBeInTheDocument();
    expect(shopName.value).toBe('Updated Corner Shop');
    await waitFor(() => {
      const update = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT');
      expect(update).toBeDefined();
      expect(JSON.parse(String(update?.[1]?.body))).toMatchObject({
        shopName: 'Updated Corner Shop',
        emailAddress: 'owner@example.test',
        pinCode: '411001',
        marketArea: 'Pune Central',
        timezone: 'Asia/Kolkata',
      });
    });
  });

  it('shows an explicit load error without presenting mock profile data', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: false,
      status: 503,
      json: async () => ({ detail: 'Profile service unavailable.' }),
    }));

    render(<MemoryRouter><SettingsPage /></MemoryRouter>);

    expect(await screen.findByRole('alert')).toHaveTextContent('Profile service unavailable.');
    expect(screen.queryByLabelText('Shop name')).not.toBeInTheDocument();
  });

  it('validates phone and PIN values before sending updates', async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true, status: 200, json: async () => profile,
    });
    vi.stubGlobal('fetch', fetchMock);

    render(<MemoryRouter><SettingsPage /></MemoryRouter>);
    const phone = await screen.findByLabelText('Phone number') as HTMLInputElement;
    fireEvent.change(phone, { target: { value: '123' } });
    const pin = screen.getByLabelText('PIN code') as HTMLInputElement;
    fireEvent.change(pin, { target: { value: '12345' } });
    fireEvent.submit(phone.closest('form')!);

    expect(await screen.findByRole('alert')).toHaveTextContent('Indian mobile number');
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });
});
