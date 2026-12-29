# CarbonTrack — Environmental Impact Tracking & Sustainability Analytics

[![CarbonTrack CI](https://github.com/swathi-r29/carbontrack/actions/workflows/ci.yml/badge.svg)](https://github.com/swathi-r29/carbontrack/actions/workflows/ci.yml)

**CarbonTrack** is a full-stack sustainability and carbon footprint tracking platform built for **individuals**, **organisations (CSR / ESG management)**, and **platform administrators**. It turns daily transport, electricity, food, and shopping activities into real-time CO₂e analytics, dynamic EcoScores, AI-powered sustainability coaching, gamification, and localized real-time email alerts.

## Live Deployment

| Service | URL |
|---|---|
| **Frontend (Vercel)** | https://carbontrack-navy.vercel.app |
| **Backend API (Render)** | https://carbontrack-backend-nrih.onrender.com |
| **Database (Cloud)** | TiDB Cloud Starter (MySQL-compatible, persistent) |

> **Note:** On Render's free tier, the backend may take ~30–60 seconds to wake up after a period of inactivity.

---

## Architecture

```mermaid
flowchart LR
    U[Browser / User] --> FE["React + Vite Frontend (Vercel)"]
    FE -->|"REST + JWT (CORS)"| BE["Spring Boot 3.5 API (Render)"]
    BE --> DB[("TiDB Cloud MySQL / H2 fallback")]
    BE --> AI["Google Gemini API (3.5-flash-lite)"]
    BE --> MAIL["Brevo / Resend HTTPS Email API"]
    U -.-> GOOG["Google OAuth 2.0"]
    GOOG -.-> BE
```

---

## Tech Stack

| Layer | Technologies |
|---|---|
| **Frontend** | React `19.2`, Vite `8.1`, Tailwind CSS `4.3`, React Router `7`, Axios, React Hook Form + Zod, Recharts, Leaflet, Tesseract.js (OCR), jsPDF / html2canvas, i18next (`9` languages), Framer Motion, Lottie |
| **Backend** | Java `17`, Spring Boot `3.5.16`, Spring Security (Stateless JWT + Google OAuth 2.0), Spring Data JPA / Hibernate, Spring Mail, Scheduled Tasks |
| **AI Assistant** | Google Gemini API (default `gemini-3.5-flash-lite`, configurable via `GEMINI_API_URL`) with connect/read timeouts, circuit-breaker cooldown, and personalized local fallback |
| **Email & Alerts** | Brevo / Resend HTTPS API (with SMTP fallback) sending localized HTML notifications |
| **Database** | TiDB Cloud Starter (MySQL-compatible) in production, file-backed H2 fallback locally, in-memory H2 for isolated tests |
| **CI / Quality** | GitHub Actions (`ci.yml`), CORS contract checker (`scripts/check-cors-contract.mjs`), JUnit 5 + Spring MockMvc (`33` tests) |

---

## User Roles & Portals

1. **Individual User (`USER`)** — personal carbon dashboard, activity logging, energy auditor, route planner, carbon offsets, goals, challenges, badges, reports, community leaderboard, AI CarbonBot, and settings.
2. **Organisation Admin (`ORG_ADMIN`)** — full user workspace plus a dedicated **11-page Enterprise CSR Portal** covering workforce analytics, monthly trends, department comparisons, employee directory & join approvals, rankings, organisation goals, custom org challenges, activity audit trails, CSR reports, and branding.
3. **Platform Admin (`ADMIN`)** — system oversight, user & role management with audit logs, organisation management, platform analytics, emission factors, and reporting.

---

## Key Features

### Authentication, Security & Profile
- Email **or** username login with BCrypt password hashing and stateless JWT (`7`-day default, `30`-day TTL with **Remember Me**).
- User registration (individual or organisation-linked with `PENDING_APPROVAL` status) and **Organisation registration** (`ORG_ADMIN` creation).
- **Google OAuth 2.0 Sign-In** (`/api/auth/google/verify`).
- **Forgot / Reset Password** flow with expiring DB-stored tokens and localized reset emails.
- Expired-JWT auto-cleanup on client storage and safe `401` handling.
- **Persistent Avatar Upload** stored as base64 data URIs (`LONGTEXT`) in the database so profile photos survive container restarts.
- Canonical CORS header allowlist (`GlobalCorsFilter.ALLOWED_HEADERS`) shared directly with `SecurityConfig`.

### Activity Logging & Carbon Calculation
- Daily logging across **Transport**, **Electricity**, **Food & Diet**, and **Shopping & Retail**.
- Receipt / bill scanning via **Tesseract.js OCR** (`/api/activity-logs/scan`).
- Seeded verified **Emission Factors** library (`69` factors) converting user inputs into kg CO₂e.
- Aggregation & benchmarking endpoints for daily, weekly, monthly, and category breakdowns.

### Dashboard & Sustainability Tools
- **Dashboard:** KPIs, trend charts, category distribution, platform comparison, goal progress, eco-streak, leaderboard preview, recent activities, and AI recommendations.
- **EcoScore (300–850):** dynamic rating combining emission performance, logging consistency streak, and active goals.
- **Energy Auditor / Simulator:** household and appliance energy impact estimation.
- **Route Planner:** interactive Leaflet map comparing routes by emissions.
- **Carbon Offsets Hub:** explore and track offset initiatives.
- **Reports:** interactive visual summaries exportable to **PDF / CSV**.

### Goals, Challenges, Badges & Community
- **Goals:** monthly carbon budgets and reduction targets with scheduled trajectory evaluation (`GoalEvaluationService`).
- **Challenges:** global eco challenges and organisation-custom challenges.
- **Badges:** automatic milestone achievements via `BadgeEventListener`.
- **Community Leaderboard:** single-pass backend query with member search, organisation filtering, streaks, eco tiers, and zero-write diff updates.

### AI CarbonBot & Personalized Recommendations
- Floating **CarbonBot** assistant powered by Gemini (`gemini-3.5-flash-lite`) with `4s` connect / `8s` read timeouts, automatic rate-limit cooldown, and emission-aware local fallback.
- Tailored recommendations targeting each user's highest emission categories.

### Real-Time Localized Email Notifications (`9` Languages)
Both the UI (`i18next`) and automated HTML emails (`EmailLocalizer`) support:
- English (`en`), Tamil (`ta`), Hindi (`hi`), Spanish (`es`), French (`fr`), German (`de`), Arabic (`ar`, RTL layout), Chinese (`zh`), Japanese (`ja`).

Triggered for welcome emails, activity-logged summaries with tips, password resets, scheduled daily reminders & weekly budget alerts (`SmartAlertSchedulerService`), challenge/badge unlocks, and on-demand **Test Email** / **Send Suggestions Email** actions.

### Organisation / CSR Enterprise Portal
- Dashboard overview, Scope analytics, monthly trends, department comparisons
- Employee directory & join-request approvals, top contributors & lowest-footprint rankings
- Organisation goals, custom org challenges, verified employee activity audit logs
- Organisation profile & branding, admin profile, and CSR/ESG reports

---

## Project Structure

```text
carbontrack/
├── .github/workflows/ci.yml        # GitHub Actions CI (CORS contract, backend tests, frontend build)
├── scripts/check-cors-contract.mjs # Verifies frontend headers exist in GlobalCorsFilter.ALLOWED_HEADERS
├── backend/                        # Spring Boot 3.5.16 API (Java 17)
│   ├── src/main/java/.../
│   │   ├── controller/             # 18 REST controllers
│   │   ├── service/                # 19 services (+ impl/)
│   │   ├── entity/                 # 12 JPA entities
│   │   ├── security/               # JWT, SecurityConfig, GlobalCorsFilter
│   │   └── dto/ repository/ config/ exception/
│   └── src/test/java/              # Unit & integration tests (33 tests)
├── frontend/                       # React 19 + Vite 8 + Tailwind CSS 4 SPA
│   ├── src/
│   │   ├── api/                    # Axios API clients
│   │   ├── components/             # Reusable UI, layout, auth, chatbot
│   │   ├── config/                 # env.js, axiosConfig.js, constants.js
│   │   ├── context/                # AuthContext, theme & app state
│   │   ├── pages/                  # User, Auth, Admin, and 11-page Org portal
│   │   ├── i18n.js                 # 9-language translations
│   │   └── utils/                  # storage, errorHandler, validators
│   ├── Dockerfile
│   └── package.json
├── docker-compose.prod.yml
├── render.yaml
└── CarbonTrack_API_Collection.json
```

---

## Backend Modules Summary

- **18 REST Controllers:** `ActivityLoggingController`, `AdminController`, `AggregationController`, `AiAssistantController`, `AlertController`, `AuthController`, `BenchmarkingController`, `ChallengeController`, `ChatController`, `EcoScoreController`, `EmissionFactorController`, `GoalController`, `GoogleAuthController`, `LeaderboardController`, `OrganisationController`, `OrganisationPortalController`, `RecommendationController`, `UserController`.
- **12 Database Entities:** `User`, `Organisation`, `ActivityLog`, `EmissionFactor`, `Goal`, `Challenge`, `UserChallenge`, `Badge`, `UserBadge`, `Alert`, `PasswordResetToken`, `RoleAuditLog`.

---

## Environment Variables

### Backend (`application-prod.properties` / Render)
| Variable | Purpose |
|---|---|
| `SPRING_PROFILES_ACTIVE` | Active profile (`prod` in deployment) |
| `PORT` | HTTP server port (default `8080`) |
| `DB_URL` / `DATABASE_URL` | JDBC MySQL/TiDB connection URL (falls back to file-backed H2 locally) |
| `DB_USERNAME` / `DB_PASSWORD` | Database credentials |
| `JWT_SECRET` | HMAC-SHA256 signing key (at least 256 bits) |
| `GEMINI_API_KEY` | Google Gemini API key for CarbonBot |
| `GEMINI_API_URL` | Optional Gemini endpoint override (default: `gemini-3.5-flash-lite`) |
| `BREVO_API_KEY` / `RESEND_API_KEY` | HTTPS email provider API keys |
| `MAIL_FROM` | Verified sender email address |
| `APP_FRONTEND_URL` | Frontend base URL for password reset and email links |
| `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` | Google OAuth 2.0 credentials |

### Frontend (`Vercel` / `.env`)
| Variable | Purpose |
|---|---|
| `VITE_API_BASE_URL` | Backend API origin (without `/api` suffix) |
| `VITE_TOKEN_KEY` | Browser storage key for JWT (`carbontrack_token`) |
| `VITE_GOOGLE_CLIENT_ID` | Google OAuth Web Client ID |

---

## Local Development

### Prerequisites
- Java **17+**
- Node.js **22+** (or `20.19+`) and npm

### 1. Run Backend
```bash
cd backend
./mvnw spring-boot:run
```
On Windows PowerShell:
```powershell
cd backend
.\mvnw.cmd spring-boot:run
```
Backend runs at `http://localhost:8080`.

### 2. Run Frontend
```bash
cd frontend
npm ci || npm install --legacy-peer-deps
npm run dev
```
Frontend runs at `http://localhost:5173`.

### 3. Docker Compose (Optional)
```bash
docker compose -f docker-compose.prod.yml up --build
```

---

## Testing & Verification

```bash
# 1. Verify frontend request headers match backend GlobalCorsFilter.ALLOWED_HEADERS
node scripts/check-cors-contract.mjs

# 2. Run backend unit & integration test suite (33 tests)
cd backend
./mvnw -B test

# 3. Build frontend production bundle
cd ../frontend
npm run build
```

Key regression tests include:
- `GlobalCorsFilterTest` — parameterized preflight header verification across auth, language, and email endpoints + `SecurityConfig` header-sync check.
- `AuthFlowIntegrationTest` — end-to-end MockMvc test covering CORS preflight, registration, email login (30-day Remember Me JWT), username login, profile fetch, language sync, and wrong-password `401` with CORS preserved.
- `EmailLocalizerTest` — multi-language email localization checks.
- `GeminiClientServiceTest` — AI timeout/error fallback checks.
- `OrganisationTenantIsolationTest`, `AdminRoleAuditTest`, `AuthRegistrationRoleTest`, `EmissionFactorServiceTest`, `OrganisationAdminServiceImplTest`, `ActivityLoggingControllerTest`.

---

## API Collection
Import [`CarbonTrack_API_Collection.json`](./CarbonTrack_API_Collection.json) into Postman or Insomnia to explore the REST endpoints.

---

## Contributors
- Maintained in [`swathi-r29/carbontrack`](https://github.com/swathi-r29/carbontrack)
