declare module 'firebase/app' {
  export interface FirebaseApp { }
  export function initializeApp(config: Record<string, string | undefined>): FirebaseApp;
}

declare module 'firebase/auth' {
  import type { FirebaseApp } from 'firebase/app';
  export interface Auth { }
  export class GoogleAuthProvider {
    setCustomParameters(parameters: Record<string, string>): void;
  }
  export function getAuth(app: FirebaseApp): Auth;
  export function signInWithPopup(auth: Auth, provider: GoogleAuthProvider): Promise<{ user: { getIdToken(): Promise<string> } }>;
  export function signOut(auth: Auth): Promise<void>;
}
