import { initializeApp, type FirebaseApp } from 'firebase/app';
import { getAuth, GoogleAuthProvider, signInWithPopup, signOut } from 'firebase/auth';

const firebaseConfig = {
  apiKey: import.meta.env.VITE_FIREBASE_API_KEY,
  authDomain: import.meta.env.VITE_FIREBASE_AUTH_DOMAIN,
  projectId: import.meta.env.VITE_FIREBASE_PROJECT_ID,
  storageBucket: import.meta.env.VITE_FIREBASE_STORAGE_BUCKET,
  messagingSenderId: import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID,
  appId: import.meta.env.VITE_FIREBASE_APP_ID,
};
let app: FirebaseApp | undefined;

export async function getGoogleIdToken(): Promise<string> {
  if (!firebaseConfig.apiKey || !firebaseConfig.authDomain || !firebaseConfig.projectId) {
    throw new Error('Google sign-in is not configured.');
  }
  const auth = getAuth(app ??= initializeApp(firebaseConfig));
  try {
    const provider = new GoogleAuthProvider();
    provider.setCustomParameters({ prompt: 'select_account' });
    const result = await signInWithPopup(auth, provider);
    const token = await result.user.getIdToken();
    await signOut(auth);
    return token;
  } catch (reason) {
    const code = (reason as { code?: string }).code;
    const messages: Record<string, string> = {
      'auth/popup-closed-by-user': 'Google sign-in was cancelled.',
      'auth/popup-blocked': 'Your browser blocked the Google popup. Allow popups and try again.',
      'auth/unauthorized-domain': 'This web address is not authorised for Google sign-in in Firebase.',
      'auth/operation-not-allowed': 'Google sign-in is not enabled in Firebase.',
    };
    throw new Error(messages[code ?? ''] ?? 'Google sign-in failed. Please try again.');
  }
}
