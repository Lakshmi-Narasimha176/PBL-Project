import { useState } from 'react';
import type { FormEvent } from 'react';
import { login, loginWithGoogle, registerOwner } from '../api/client';

declare global {
  interface Window {
    firebase?: any;
  }
}

const firebaseConfig = {
  apiKey: import.meta.env.VITE_FIREBASE_API_KEY as string | undefined,
  authDomain: import.meta.env.VITE_FIREBASE_AUTH_DOMAIN as string | undefined,
  projectId: import.meta.env.VITE_FIREBASE_PROJECT_ID as string | undefined,
  storageBucket: import.meta.env.VITE_FIREBASE_STORAGE_BUCKET as string | undefined,
  messagingSenderId: import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID as string | undefined,
  appId: import.meta.env.VITE_FIREBASE_APP_ID as string | undefined,
};

function firebaseAuth() {
  if (!window.firebase) throw new Error('Google sign-in is still loading. Please try again.');
  if (!firebaseConfig.apiKey) throw new Error('Google sign-in is not configured.');
  if (!window.firebase.apps.length) window.firebase.initializeApp(firebaseConfig);
  return window.firebase.auth();
}

interface AuthPageProps {
  onAuthenticated: (token: string, shopName: string) => void;
}

export function AuthPage({ onAuthenticated }: AuthPageProps) {
  const [creatingAccount, setCreatingAccount] = useState(false);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const [values, setValues] = useState({
    shopName: '', shopLocation: '', ownerName: '', email: '', password: '', passwordConfirmation: '',
  });

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError('');
    setLoading(true);
    try {
      const response = creatingAccount
        ? await registerOwner(values)
        : await login(values.email, values.password);
      onAuthenticated(response.accessToken, response.shopName);
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Unable to sign in.');
    } finally {
      setLoading(false);
    }
  }

  async function signInWithGoogle() {
    setError('');
    setLoading(true);
    try {
      const auth = firebaseAuth();
      const provider = new window.firebase.auth.GoogleAuthProvider();
      const result = await auth.signInWithPopup(provider);
      const idToken = await result.user.getIdToken();
      const response = await loginWithGoogle(idToken);
      onAuthenticated(response.accessToken, response.shopName);
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Google sign-in failed.');
    } finally {
      setLoading(false);
    }
  }

  return (
    <section className="auth-card" aria-labelledby="auth-heading">
      <p className="eyebrow">Private shop workspace</p>
      <h1 id="auth-heading">{creatingAccount ? 'Create your SmartStock account' : 'Welcome back'}</h1>
      <p className="intro">
        {creatingAccount
          ? 'Create an owner account to keep your inventory and purchasing data private.'
          : 'Sign in to see your shop dashboard and manage purchases.'}
      </p>
      {!creatingAccount && (
        <>
          <button className="button button-secondary" type="button" disabled={loading} onClick={signInWithGoogle}>
            {loading ? 'Please wait…' : 'Continue with Google'}
          </button>
          <p className="field-hint">Use the Google account linked to your existing SmartStock account.</p>
        </>
      )}
      <form className="stack-form" onSubmit={submit}>
        {creatingAccount && (
          <>
            <label>Shop name<input required maxLength={150} value={values.shopName}
              onChange={(event) => setValues({ ...values, shopName: event.target.value })} /></label>
            <label>Shop location<input required maxLength={255} value={values.shopLocation}
              onChange={(event) => setValues({ ...values, shopLocation: event.target.value })} /></label>
            <label>Owner name<input required maxLength={150} value={values.ownerName}
              onChange={(event) => setValues({ ...values, ownerName: event.target.value })} /></label>
          </>
        )}
        <label>Email<input required type="email" autoComplete="email" value={values.email}
          onChange={(event) => setValues({ ...values, email: event.target.value })} /></label>
        <label>Password<input required type="password" autoComplete={creatingAccount ? 'new-password' : 'current-password'}
          value={values.password} onChange={(event) => setValues({ ...values, password: event.target.value })} /></label>
        {creatingAccount && (
          <>
            <p className="field-hint">Use 12+ characters with uppercase, lowercase, a number, and a symbol.</p>
            <label>Confirm password<input required type="password" autoComplete="new-password" value={values.passwordConfirmation}
              onChange={(event) => setValues({ ...values, passwordConfirmation: event.target.value })} /></label>
          </>
        )}
        {error && <p className="form-error" role="alert">{error}</p>}
        <button className="button button-primary" type="submit" disabled={loading}>
          {loading ? 'Please wait…' : creatingAccount ? 'Create account' : 'Sign in with email'}
        </button>
      </form>
      <button className="text-button" type="button" onClick={() => {
        setError(''); setCreatingAccount(!creatingAccount);
      }}>
        {creatingAccount ? 'Already have an account? Sign in' : 'New to SmartStock? Create an account'}
      </button>
    </section>
  );
}
