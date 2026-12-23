# SmartStock Google Sign-In

SmartStock uses Firebase Authentication's Google provider in the browser and keeps SmartStock's existing JWT session model. Google access or refresh tokens are not stored.

## Flow

1. The frontend loads the Firebase browser SDK lazily and opens Google's popup provider.
2. Firebase returns an ID token to the browser.
3. The browser sends only that ID token to `POST /api/v1/auth/google` over the configured HTTPS API origin.
4. Spring verifies the Firebase token signature against Google's JWK endpoint and validates the Firebase issuer, project audience, expiration, subject, and `email_verified` claim.
5. SmartStock finds the account by the immutable Firebase subject, or links it to an existing account only when the server-verified email matches. It then issues the normal SmartStock JWT.
6. All subsequent requests use the SmartStock JWT and existing shop-scoped authorization.

An unknown Google identity is rejected; Google sign-in does not silently create a shop. A password-authenticated owner can explicitly link the identity through the protected `POST /api/v1/auth/google/link` endpoint using the same verified Google ID token. The token email must match the owner account and a Firebase subject cannot be linked to another owner.

## Configuration

Frontend `frontend/.env`:

```dotenv
VITE_FIREBASE_API_KEY=your_google_api_key_here
VITE_FIREBASE_AUTH_DOMAIN=your-project.firebaseapp.com
VITE_FIREBASE_PROJECT_ID=your-project-id
VITE_FIREBASE_STORAGE_BUCKET=your-project.firebasestorage.app
VITE_FIREBASE_MESSAGING_SENDER_ID=your_sender_id
VITE_FIREBASE_APP_ID=your_firebase_app_id
```

These are browser configuration values. The API key is not a backend credential, but it must still be restricted in Google Cloud and never replaced with a private service-account key. The example file contains placeholders only.

Backend:

```dotenv
FIREBASE_PROJECT_ID=your-project-id
SMARTSTOCK_JWT_SECRET=from-secret-manager
SMARTSTOCK_CORS_ALLOWED_ORIGINS=https://your-frontend.example
```

`FIREBASE_PROJECT_ID` controls the trusted Firebase issuer and audience. The backend does not accept a frontend-supplied email, subject, shop ID, or SmartStock JWT in place of verification.

## Firebase console setup

Enable the Google provider in the existing Firebase project. Add local development hosts and the exact production frontend hostname to Firebase Authentication authorized domains. Because SmartStock uses a popup flow, no new backend redirect URI is required; the deployed frontend origin must be authorized and the backend CORS allowlist must contain the same exact HTTPS origin.

## Local testing

1. Copy the frontend example to `frontend/.env` and fill the existing Firebase project values through the local secret/configuration process.
2. Set `FIREBASE_PROJECT_ID` and the normal SmartStock JWT/database variables for Spring.
3. Start the backend and frontend on the authorized local origin.
4. Use **Continue with Google**. A successful popup must be followed by a `POST /api/v1/auth/google` request and a normal SmartStock JWT response.
5. Verify cancellation, invalid/expired tokens, unverified email, unknown account, and shop isolation. Use the automated tests for the negative cases; never place production tokens in tests or logs.

## Security and troubleshooting

- Do not log Firebase ID tokens, Google authorization codes, or SmartStock JWTs.
- A popup cancellation is shown as a recoverable message; email/password login remains available.
- `Google sign-in is not configured` means one or more `VITE_FIREBASE_*` values are missing.
- `Authentication failed` means the backend rejected the token, the email is unverified, the Firebase project/audience is wrong, or the identity is not linked.
- A Google API key previously appeared in public Git history. Treat it as compromised, rotate/restrict it in Google Cloud, and keep only placeholders in Git. History cleanup or alert closure must follow the repository owner's GitHub security procedure.
