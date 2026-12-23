import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { AuthPage } from './AuthPage';
import { login, loginWithGoogle } from '../api/client';
import { signInWithGooglePopup } from '../api/firebaseAuth';

vi.mock('../api/client', () => ({
  login: vi.fn(),
  loginWithGoogle: vi.fn(),
  registerOwner: vi.fn(),
}));

vi.mock('../api/firebaseAuth', () => ({
  signInWithGooglePopup: vi.fn(),
}));

const response = {
  accessToken: 'smartstock-token', tokenType: 'Bearer', expiresAt: '2026-01-01T00:00:00Z',
  ownerName: 'Owner', ownerEmail: 'owner@example.com',
  shopName: 'Corner Shop',
};

describe('AuthPage Google sign-in', () => {
  it('renders Google and preserves the email/password form', () => {
    render(<AuthPage onAuthenticated={vi.fn()} />);
    expect(screen.getByRole('button', { name: /continue with google/i })).toBeInTheDocument();
    expect(screen.getByLabelText('Email')).toBeInTheDocument();
    expect(screen.getByLabelText('Password')).toBeInTheDocument();
  });

  it('sends the Firebase ID token to the backend and stores the returned session', async () => {
    vi.mocked(signInWithGooglePopup).mockResolvedValue({
      idToken: 'firebase-id-token', email: 'owner@example.com', displayName: 'Owner',
    });
    vi.mocked(loginWithGoogle).mockResolvedValue(response);
    const onAuthenticated = vi.fn();
    render(<AuthPage onAuthenticated={onAuthenticated} />);

    fireEvent.click(screen.getByRole('button', { name: /continue with google/i }));

    await waitFor(() => expect(onAuthenticated).toHaveBeenCalledWith('smartstock-token', 'Corner Shop'));
    expect(loginWithGoogle).toHaveBeenCalledWith('firebase-id-token');
  });

  it('shows a cancellation/failure without affecting the password form', async () => {
    vi.mocked(signInWithGooglePopup).mockRejectedValue(new Error('Google sign-in was cancelled.'));
    render(<AuthPage onAuthenticated={vi.fn()} />);

    fireEvent.click(screen.getByRole('button', { name: /continue with google/i }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Google sign-in was cancelled.');
    expect(screen.getByLabelText('Email')).toBeInTheDocument();
    expect(login).not.toHaveBeenCalled();
  });
});
