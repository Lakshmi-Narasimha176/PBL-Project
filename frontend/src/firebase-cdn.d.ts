declare module 'https://www.gstatic.com/firebasejs/13.5.1/firebase-app.js' {
  export function getApps(): unknown[];
  export function getApp(): object;
  export function initializeApp(config: Record<string, string | undefined>): object;
}

declare module 'https://www.gstatic.com/firebasejs/13.5.1/firebase-auth.js' {
  export class GoogleAuthProvider {
    setCustomParameters(parameters: Record<string, string>): void;
  }
  export function getAuth(app: object): object;
  export function signInWithPopup(auth: object, provider: GoogleAuthProvider): Promise<{
    user: {
      getIdToken(): Promise<string>;
      email: string | null;
      displayName: string | null;
    };
  }>;
}
