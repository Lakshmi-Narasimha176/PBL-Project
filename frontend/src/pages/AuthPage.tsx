import { useState } from 'react';
import type { FormEvent } from 'react';
import { GoogleAccountSetupRequiredError, login, loginWithGoogle, registerOwner } from '../api/client';
import { signInWithGooglePopup } from '../api/firebaseAuth';

interface AuthPageProps {
  onAuthenticated: (token: string, shopName: string) => void;
}

export function AuthPage({ onAuthenticated }: AuthPageProps) {
  const [creatingAccount, setCreatingAccount] = useState(false);
  const [googleSetup, setGoogleSetup] = useState(false);
  const [googleIdToken, setGoogleIdToken] = useState('');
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
      const response = googleSetup
        ? await loginWithGoogle(googleIdToken, values.shopName, values.shopLocation)
        : creatingAccount
          ? await registerOwner(values)
          : await login(values.email, values.password);
      onAuthenticated(response.accessToken, response.shopName);
    } catch (reason) {
      if (reason instanceof GoogleAccountSetupRequiredError) {
        setGoogleIdToken(reason.idToken);
        setGoogleSetup(true);
        setCreatingAccount(false);
        setError('Enter your shop name and location to finish creating your SmartStock account.');
      } else {
        setError(reason instanceof Error ? reason.message : 'Unable to complete sign in.');
      }
    } finally {
      setLoading(false);
    }
  }

  async function signInGoogle() {
    setError('');
    setLoading(true);
    try {
      const identity = await signInWithGooglePopup();
      setValues((current) => ({
        ...current,
        email: identity.email ?? current.email,
        ownerName: identity.displayName ?? current.ownerName,
      }));
      const response = await loginWithGoogle(identity.idToken);
      onAuthenticated(response.accessToken, response.shopName);
    } catch (reason) {
      if (reason instanceof GoogleAccountSetupRequiredError) {
        setGoogleIdToken(reason.idToken);
        setGoogleSetup(true);
        setCreatingAccount(false);
        setError('This Google account is new to SmartStock. Enter your shop name and location to continue.');
      } else {
        setError(reason instanceof Error ? reason.message : 'Google sign-in could not be completed.');
      }
    } finally {
      setLoading(false);
    }
  }

  return (
    <section className="auth-card" aria-labelledby="auth-heading">
      <p className="eyebrow">Private shop workspace</p>
      <h1 id="auth-heading">
        {googleSetup ? 'Set up your shop' : creatingAccount ? 'Create your SmartStock account' : 'Welcome back'}
      </h1>
      <p className="intro">
        {googleSetup
          ? 'Your Google account is verified. Add your shop details to finish setup.'
          : creatingAccount
            ? 'Create an owner account to keep your inventory and purchasing data private.'
            : 'Sign in to see your shop dashboard and manage purchases.'}
      </p>
      <form className="stack-form" onSubmit={submit}>
        {(creatingAccount || googleSetup) && (
          <>
            <label>
              Shop name
              <input required maxLength={150} value={values.shopName}
                onChange={(event) => setValues({ ...values, shopName: event.target.value })} />
            </label>
            <label>
              Shop location
              <input required maxLength={255} value={values.shopLocation}
                onChange={(event) => setValues({ ...values, shopLocation: event.target.value })} />
            </label>
          </>
        )}
        {creatingAccount && (
          <label>
            Owner name
            <input required maxLength={150} value={values.ownerName}
              onChange={(event) => setValues({ ...values, ownerName: event.target.value })} />
          </label>
        )}
        {!googleSetup && (
          <>
            <label>
              Email
              <input required type="email" autoComplete="email" value={values.email}
                onChange={(event) => setValues({ ...values, email: event.target.value })} />
            </label>
            <label>
              Password
              <input required type="password" autoComplete={creatingAccount ? 'new-password' : 'current-password'}
                value={values.password} onChange={(event) => setValues({ ...values, password: event.target.value })} />
            </label>
            {creatingAccount && (
              <>
                <p className="field-hint">Use 12+ characters with uppercase, lowercase, a number, and a symbol.</p>
                <label>
                  Confirm password
                  <input required type="password" autoComplete="new-password" value={values.passwordConfirmation}
                    onChange={(event) => setValues({ ...values, passwordConfirmation: event.target.value })} />
                </label>
              </>
            )}
          </>
        )}
        {error && <p className="form-error" role="alert">{error}</p>}
        <button className="button button-primary" type="submit" disabled={loading}>
          {loading ? 'Please wait…' : googleSetup ? 'Finish shop setup' : creatingAccount ? 'Create account' : 'Sign in'}
        </button>
      </form>
      {!googleSetup && (
        <>
          <div className="auth-divider"><span>or</span></div>
          <button className="button google-button" type="button" onClick={signInGoogle} disabled={loading}>
            <span className="google-mark" aria-hidden="true">G</span>
            Continue with Google
          </button>
        </>
      )}
      <button className="text-button" type="button" onClick={() => {
        setError('');
        setGoogleSetup(false);
        setGoogleIdToken('');
        setCreatingAccount(!creatingAccount);
      }}>
        {googleSetup
          ? 'Back to sign in'
          : creatingAccount ? 'Already have an account? Sign in' : 'New to SmartStock? Create an account'}
      </button>
    </section>
  );
}
