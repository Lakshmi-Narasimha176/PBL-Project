# SmartStock ARM64 validation

Validated on 2026-12-22 with Docker Desktop `linux/amd64` host using ARM64 emulation. The images and MySQL binary were ARM64; performance numbers are emulated-host measurements and are not native ARM64 hardware benchmarks.

## Results

- Backend image: built successfully with `docker buildx build --platform linux/arm64`; image inspection: `arm64/linux`.
- AI image: built successfully with `docker buildx build --platform linux/arm64`; image inspection: `arm64/linux`.
- MySQL: MySQL Community Server 8.4.13 running from `mysql:8.4` with `linux/arm64` platform.
- Flyway: clean container startup validated and applied 11 migrations successfully, ending at `v11`.
- Backend health: `GET /api/v1/health` returned HTTP 200.
- AI health: `GET /health` returned HTTP 200.
- MySQL integration tests: Sales and notification workflows passed 6/6 tests against the ARM64 MySQL container.
- Existing unit tests: backend 116 passed, 8 skipped; AI service 45 passed.

## Resource snapshot under emulation

- AI service: approximately 242 MiB RAM; approximately 110% CPU during sampling.
- Backend: approximately 655 MiB RAM; approximately 222% CPU during sampling.
- MySQL: approximately 590 MiB RAM; approximately 89% CPU during sampling.

## Remaining blocker

The repository contains migration files V1 through V11 only. There are no V12–V32 files to execute, so V1–V32 validation cannot be truthfully marked complete. Billing/procurement/invoice end-to-end coverage also requires corresponding runnable seeded workflow tests; the available ARM64 integration coverage exercised sales and notification persistence, while AI contract/unit coverage passed separately.
