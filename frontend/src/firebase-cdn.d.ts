declare module 'https://www.gstatic.com/firebasejs/13.5.1/firebase-app.js' {
  export function getApps(): unknown[];
  export function getApp(): unknown;
  export function initializeApp(config: Record<string, string | undefined>): unknown;
}

declare module 'https://www.gstatic.com/firebasejs/13.5.1/firebase-auth.js' {
  export class GoogleAuthProvider {
    setCustomParameters(parameters: Record<string, string>): void;
  }
  export function getAuth(app: unknown): unknown;
  export function signInWithPopup(auth: unknown, provider: GoogleAuthProvider): Promise<{
    user: { getIdToken(): Promise<string>; email: string | null; displayName: string | null };
  }>;
}
