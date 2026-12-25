import { getApps, getApp, initializeApp } from 'firebase/app';
import { getAuth, GoogleAuthProvider, signInWithPopup } from 'firebase/auth';

const firebaseConfig = {
  apiKey: import.meta.env.VITE_FIREBASE_API_KEY as string | undefined,
  authDomain: import.meta.env.VITE_FIREBASE_AUTH_DOMAIN as string | undefined,
  projectId: import.meta.env.VITE_FIREBASE_PROJECT_ID as string | undefined,
  storageBucket: import.meta.env.VITE_FIREBASE_STORAGE_BUCKET as string | undefined,
  messagingSenderId: import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID as string | undefined,
  appId: import.meta.env.VITE_FIREBASE_APP_ID as string | undefined,
};

export interface GoogleIdentity {
  idToken: string;
  email: string | null;
  displayName: string | null;
}

export async function signInWithGooglePopup(): Promise<GoogleIdentity> {
  const requiredConfigKeys = ['apiKey', 'authDomain', 'projectId', 'appId'] as const;
  const missing = requiredConfigKeys.filter(key => !firebaseConfig[key]?.trim());
  if (missing.length > 0) {
    throw new Error(`Google sign-in is not configured. Missing: ${missing.join(', ')}.`);
  }

  const app = getApps().length > 0 ? getApp() : initializeApp(firebaseConfig);
  const auth = getAuth(app);
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: 'select_account' });
  try {
    const credential = await signInWithPopup(auth, provider);
    return {
      idToken: await credential.user.getIdToken(),
      email: credential.user.email,
      displayName: credential.user.displayName,
    };
  } catch (error) {
    const code = error && typeof error === 'object' && 'code' in error
      ? String((error as { code?: string }).code ?? '') : '';
    if (code === 'auth/popup-closed-by-user' || code === 'auth/cancelled-popup-request') {
      throw new Error('Google sign-in was cancelled.');
    }
    if (code === 'auth/unauthorized-domain') {
      throw new Error('Google sign-in is not enabled for this website origin. Add the current host under Firebase Authentication → Settings → Authorized domains.');
    }
    if (code === 'auth/popup-blocked') {
      throw new Error('The browser blocked the Google sign-in popup. Allow popups for this SmartStock site and try again.');
    }
    throw new Error('Google sign-in could not be completed. Please try again.');
  }
}
