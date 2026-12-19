# Firebase Google sign-in setup

SmartStock uses Firebase Authentication to verify Google accounts in the browser. The browser sends the Firebase ID token to `POST /api/v1/auth/google`. Spring Boot validates its signature, issuer, audience, expiry and verified-email claim, then returns the existing SmartStock bearer token used by all API routes.

## Firebase Console

1. Open Firebase project `smart-stock-6c97f`.
2. Go to **Authentication → Sign-in method** and enable **Google**.
3. Under **Authentication → Settings → Authorized domains**, add the domains where the frontend runs. For local development, include `localhost` and `127.0.0.1` as appropriate.
4. Confirm the Firebase web app configuration matches the values in `frontend/.env`.

## Local configuration

Copy `frontend/.env.example` to `frontend/.env`. The supplied Firebase web configuration is populated there. Vite exposes only `VITE_*` variables to the browser; Firebase web API keys identify the project and are not server credentials. Apply appropriate API-key restrictions in Google Cloud/Firebase.

For Spring Boot, set `FIREBASE_PROJECT_ID=smart-stock-6c97f`. The backend defaults to this project ID. Keep the regular SmartStock JWT secret configured as documented in the main README: Firebase ID tokens are verified and exchanged for SmartStock's own short-lived access token.

## First-time Google users

- If the verified email already belongs to a SmartStock shop owner, Google sign-in opens that existing shop.
- Otherwise, SmartStock asks for the shop name and location, creates the owner/shop account, and issues a SmartStock token.
- A random password hash is stored for Google-created accounts; no password is shown or sent to the user.

## Local run

Start MySQL and the Spring Boot backend using the existing setup instructions, then run the frontend:

```powershell
cd frontend
npm ci
npm run dev
```

Open `http://127.0.0.1:5173`. The backend must run on port 8080 and Firebase's authorized domain list must include the local host.

## Security notes

No Firebase Admin credentials or service-account JSON is used in the frontend. The backend verifies ID tokens using Google's published signing keys and checks the configured Firebase project audience. Never add service-account files or private credentials to the repository.
