import { appConfig } from '../config/environment';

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
  const requiredConfig = Object.entries(firebaseConfig).filter(([, value]) => !value?.trim());
  if (requiredConfig.length > 0) {
    throw new Error(`Firebase is not configured. Add these values to frontend/.env: ${requiredConfig.map(([key]) => key).join(', ')}.`);
  }

  const [appSdk, authSdk] = await Promise.all([
    import(/* @vite-ignore */ 'https://www.gstatic.com/firebasejs/13.5.1/firebase-app.js'),
    import(/* @vite-ignore */ 'https://www.gstatic.com/firebasejs/13.5.1/firebase-auth.js'),
  ]);

  const app = appSdk.getApps().length > 0 ? appSdk.getApp() : appSdk.initializeApp(firebaseConfig);
  const auth = authSdk.getAuth(app);
  const provider = new authSdk.GoogleAuthProvider();
  provider.setCustomParameters({ prompt: 'select_account' });

  const credential = await authSdk.signInWithPopup(auth, provider);
  return {
    idToken: await credential.user.getIdToken(),
    email: credential.user.email,
    displayName: credential.user.displayName,
  };
}
