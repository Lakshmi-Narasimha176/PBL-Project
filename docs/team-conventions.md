# Team integration conventions

- Keep feature branches small and reviewable; do not push without the project owner's approval.
- Agree on DTOs, endpoint behavior, migration ownership, and error responses before parallel implementation.
- One migration file per schema change; never edit an already-shared migration.
- Keep controllers thin, enforce authorization in backend service/query paths, and keep transactions in the backend.
- Use stable response contracts and avoid leaking entities across API boundaries.
- Add tests with each feature. Verify cross-shop access is denied before exposing shop-owned data.
- Do not log credentials, tokens, customer identifiers, or detailed shop financial/inventory records.
- AI service changes must preserve analytical-only behavior and must not add database credentials.
- Do not commit `.env`, `.venv`, `node_modules`, build outputs, local DB files, or generated secrets.
- No service may claim production security readiness until its authentication and authorization behavior has been implemented and verified.
