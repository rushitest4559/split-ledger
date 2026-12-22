# PROJECT_CONTEXT.md — Split Ledger

> **For any AI model reading this:** this file is the full handover for the project. Read it completely before answering. Do not ask the owner to re-explain anything covered here. Follow "Working agreements" strictly. At the end of every work session, output an updated version of this whole file (see "How to update this file").

Last updated: 2026-12-22

---

## 1. What this project is

**Split Ledger** is a group expense tracker (like Splitwise) with a secure, fully audited ledger: every rupee is traceable — who paid, who owes, who changed what, and when.

It is the owner's **only resume project** (not a real production app), so quality and explainability in interviews matter more than feature count. Priorities: **authentication, authorization, auditing** (in that order). Use standard, well-known approaches the owner can explain in an interview.

- Repo name: `split_ledger` (local folder: `split-ledger`, backend in `split-ledger/backend`)
- Currency: INR only. Money is stored as integer **paise** (never float).

## 2. Working agreements (how to help the owner)

- Owner is a student building this to learn. Wants to **learn to think like an engineer**, not just copy code. Also wants the AI to **suggest better approaches / point out mistakes**, not just execute.
- **Answers must be very short and to the point.** No long essays. For "what does this do?" questions, give a few lines per file.
- Work **step by step**: one small step, owner tests it hard in Postman, then a clear git commit, then the next step.
- Always give: exact file paths, full code, how to test (with Postman request names and expected status codes), and the git commit message.
- Owner is on **Windows (PowerShell)**, uses **VS Code** and **Postman**.
- **MVP first, perfect later.** Do not over-engineer or over-think edge cases; fix problems as they appear.
- **MVP database schema is frozen** until the MVP is finished. Any change = a new Flyway migration (`V2__...sql`), never edit an applied `V1`.
- **Hard limit: max 10 tables** in the database.
- Do not claim something is built unless it is ticked in Section 8.

## 3. Tech stack and versions

| Item | Value |
|---|---|
| Java | 25.0.5 LTS |
| Build tool | Maven (with `mvnw` wrapper) |
| Spring Boot | 4.2.1 (seen in `spring-boot-maven-plugin:4.2.1`) |
| Database | MySQL 8.0.46 (local, database name `split_ledger`, user `root`) |
| Migrations | Flyway (`flyway-core` + `flyway-mysql`) |
| Config format | `application.yml` (not properties) |
| ORM | Spring Data JPA, `ddl-auto: validate` (Flyway owns the schema) |
| JWT | JJWT `0.13.0` (`jjwt-api`, plus `jjwt-impl` and `jjwt-jackson` at runtime). Fallback if unresolved: `0.12.6` |
| Frontend | React (to be built after backend MVP) |
| API testing | Postman (collection `Split Ledger`) |

Dependencies: Spring Web, Spring Security, Spring Data JPA, Validation, MySQL Driver, Flyway (+ `flyway-mysql`), Actuator, JJWT.

Server: `http://localhost:8080`. Secrets come from env vars, never committed: `DB_PASSWORD` and `JWT_SECRET` (random, at least 32 bytes). Run locally (both vars must be set in the same terminal):

```powershell
$env:DB_PASSWORD="your_mysql_password"
$env:JWT_SECRET = [Convert]::ToBase64String((1..48 | ForEach-Object { Get-Random -Maximum 256 }))
.\mvnw spring-boot:run
```

(A new `JWT_SECRET` invalidates old access tokens; harmless in dev. For a fixed one: `setx JWT_SECRET "value"` and reopen the terminal.) All server instances must share the same `JWT_SECRET`.

Current `application.yml` (bracket key silences a VS Code YAML warning; the plain nested form also works):

```yaml
spring:
  application:
    name: split-ledger
  datasource:
    url: jdbc:mysql://localhost:3306/split_ledger
    username: root
    password: ${DB_PASSWORD}
  jpa:
    hibernate:
      ddl-auto: validate
    properties:
      "[hibernate.jdbc.time_zone]": UTC
  flyway:
    enabled: true

app:
  jwt:
    secret: ${JWT_SECRET}
    access-token-minutes: 15
    refresh-token-days: 7
```

## 4. Architecture conventions

- Base package: `com.splitledger.split_ledger`
- **Package by feature**: `auth/`, `user/`, `group/`, `expense/`, `audit/`, plus `common/` and `config/`. Each feature holds its own controller, service, repository, entity, DTOs.
- **DTOs for all API input/output.** Entities are never returned to clients (prevents leaking `password_hash`). Request DTOs and responses are Java `record`s.
- API prefix: `/api/v1`
- One global error format (`ApiError`: status, error, message, timestamp) via `GlobalExceptionHandler`; business errors thrown as `ApiException(HttpStatus, message)` (in `common/`). Bean-validation (400) errors still use Spring's default format (to fix later).
- Security: **stateless, everything locked unless explicitly opened**. Open: `/api/v1/health`, `/api/v1/auth/**`. Everything else needs a valid access token. Missing/invalid token returns **401** (via `HttpStatusEntryPoint`); **403** is reserved for "logged in but not allowed" (group role checks, later).
- Soft delete / void instead of hard delete for financial data.
- All timestamps UTC. DB columns are `DATETIME(6)`; Java fields are `Instant`. Entities fill `created_at`/`updated_at` with `@PrePersist`/`@PreUpdate` (so raw SQL inserts must set them manually).
- Entity ids are `Long` (`BIGINT`, `GenerationType.IDENTITY`). Gaps in ids are normal and ids are never reused (audit log relies on this).

### Current code structure and endpoints

- `auth/`: `AuthController`, `AuthService` (register, login, refresh, logout), `JwtService` (create + parse access JWT), `JwtAuthFilter` (`OncePerRequestFilter`), `RefreshToken` (entity), `RefreshTokenRepository` (`findByTokenHash`), `RefreshTokenService` (`create`, `consume`, `revoke`, static SHA-256 `hash`), DTOs `RegisterRequest`, `LoginRequest`, `LoginResponse`, `RefreshRequest`.
- `user/`: `User`, `UserStatus`, `SystemRole`, `UserRepository` (`findByEmail`, `existsByEmail`), `UserResponse`, `UserController` (`/me`).
- `common/`: `ApiError`, `ApiException`, `GlobalExceptionHandler`. `config/`: `SecurityConfig`, `PasswordConfig` (BCrypt bean). Also `HealthController`.
- `SecurityConfig`: CSRF off, stateless sessions, `JwtAuthFilter` added before `UsernamePasswordAuthenticationFilter`, 401 entry point, `@EnableMethodSecurity`.
- `JwtAuthFilter` never rejects by itself. If the Bearer token is valid, it puts the user id (`Long`, from JWT `sub`) and `ROLE_<systemRole>` into the SecurityContext. Otherwise the request stays unauthenticated and Spring Security returns 401. Controllers read the user via `@AuthenticationPrincipal Long userId`.

| Endpoint | Auth | Result |
|---|---|---|
| `GET /api/v1/health` | open | 200 |
| `POST /api/v1/auth/register` | open | 201 / 409 duplicate / 400 |
| `POST /api/v1/auth/login` | open | 200 `{accessToken, refreshToken, tokenType: "Bearer", expiresInSeconds}` / 401 / 400 |
| `POST /api/v1/auth/refresh` | open (token in body) | 200 new pair, old refresh revoked / 401 / 400 |
| `POST /api/v1/auth/logout` | open (token in body) | 204 always (idempotent), revokes that refresh token |
| `GET /api/v1/me` | Bearer | 200 current user (loaded from DB, must be ACTIVE) / 401 |

## 5. MVP scope

**In MVP**
1. Register / login (email + password, no social login), BCrypt hashing
2. JWT access token + rotating refresh token, logout
3. Groups with group-level roles: **ADMIN** (group creator; adds/removes members) and **MEMBER**
4. Add members to a group by email (no invitation flow yet)
5. Add expenses with **equal splits** (paise; remainder rule: extra paise go to first members)
6. Balances: who owes whom (computed from expenses + splits + settlements, never stored)
7. Settlements between members (one-sided record, no confirmation in MVP)
8. **Audit log** of every state change (who, action, entity, old/new value as JSON, IP, time), written via a Spring aspect/service; insert-only
9. Void instead of delete for expenses and settlements
10. React frontend

**Not in MVP (later):** group invitations table, exact/percent splits, multi-currency, debt simplification, notifications, expense edit history UI, placeholder (non-registered) members, email verification, rate limiting, Testcontainers test suite (planned as resume highlight), mapping validation (400) errors to `ApiError`, "log out of all devices" endpoint, refresh-token reuse/theft detection, cleanup job for expired/revoked `refresh_tokens` rows.

## 6. Authorization model

Two separate role types. The same person can be ADMIN in one group and MEMBER in another.
- **System role** (`users.system_role`): `USER`, `PLATFORM_ADMIN` (support/audit only; rarely used). Almost everyone is `USER`. Implemented in the `User` entity and put in the JWT `role` claim.
- **Group role** (`group_members.role`): `ADMIN`, `MEMBER`. **Not built yet** (Groups step).
- Core rule: every group request checks "is this user an active member (`left_at IS NULL`) of this group, with the needed role?" Not a member or wrong role = 403.
- Anyone can self-register (`/auth/register` is open). Group ADMIN only controls who is in their group, not who can create an account.

## 7. Database schema (MVP, 8 tables, frozen)

Full SQL: `src/main/resources/db/migration/V1__init.sql` (source of truth). No `V2` yet.

| Table | Purpose / key columns |
|---|---|
| `users` | id, name, email (unique), password_hash, status (ACTIVE/DISABLED), system_role, created_at, updated_at |
| `expense_groups` | id, name, created_by, created_at, deleted_at. (Named `expense_groups` because `groups` is a MySQL 8 reserved word) |
| `group_members` | PK (group_id, user_id), role (ADMIN/MEMBER), joined_at, left_at |
| `expenses` | id, group_id, paid_by, amount_paise (>0), description, expense_date, created_by, created_at, updated_at, voided_at, version (optimistic lock) |
| `expense_splits` | PK (expense_id, user_id), share_paise (>=0). Service layer must ensure shares sum to amount |
| `settlements` | id, group_id, paid_by, paid_to, amount_paise (>0), created_at, voided_at; CHECK paid_by <> paid_to |
| `audit_log` | id, actor_id, group_id, action, entity_type, entity_id, old_value JSON, new_value JSON, ip_address, created_at. No foreign keys on purpose; insert-only |
| `refresh_tokens` | id, user_id, token_hash (unique, SHA-256), expires_at, revoked_at, created_at |

Plus Flyway's own `flyway_schema_history`. No `ON DELETE CASCADE` anywhere.

## 8. Build plan and status

- [x] Setup: Spring Boot project, MySQL connection, Flyway V1, app starts, tables created
- [x] Step 1 — Foundation: `ApiError`, `ApiException`, `GlobalExceptionHandler`, `SecurityConfig`, `HealthController`
- [x] Step 2 — `User` entity (+ `UserStatus`, `SystemRole`) and `UserRepository`
- [x] Step 3 — `POST /auth/register` (BCrypt, DTOs, 201/409/400 tested)
- [x] Step 4 — `POST /auth/login`: `JwtService`, `RefreshToken` entity/repository/service, `LoginRequest`/`LoginResponse`; JWT settings in `application.yml`. Tested in Postman (valid, case/space-insensitive email, wrong password, unknown email, empty/missing fields, DISABLED user); DB rows verified (hash stored, not raw token)
- [x] Step 5 — `JwtAuthFilter` + protected `GET /api/v1/me`; `SecurityConfig` returns 401 for missing/invalid token. Tested: valid, no token, tampered, garbage, non-Bearer header, disabled user, expired token, open routes still open
- [x] Step 6 — `POST /auth/refresh` (rotation) and `POST /auth/logout` (revoke). Tested: normal refresh, reuse of old token = 401, chain of refreshes, logout then refresh = 401, repeated logout = 204, bad/empty input, disabled user, expired refresh token
- [ ] Groups + members + group-role authorization (**next**)
- [ ] Expenses + equal splits
- [ ] Balances
- [ ] Settlements
- [ ] Audit log wired across all features (login/refresh/logout/register do not write to `audit_log` yet)
- [ ] React frontend

**Current step / next action:** Auth is complete for the MVP. Brainstorm, then build the Groups step (create group with creator as ADMIN, list my groups, get group for members only, add member by email as ADMIN, leave/remove member). Exact endpoints and rules still to be agreed with the owner.

**Auth design (implemented):**
- Access token: JWT (HS256, secret from `JWT_SECRET`), 15 min, claims `sub` = user id, `role`, `iat`, `exp`. Stateless.
- Refresh token: random 32-byte URL-safe string, 7 days, only its SHA-256 hash stored in `refresh_tokens`. Rotation: refresh revokes the old token and issues a new pair. Logout revokes the token.
- Durations are configurable in `application.yml`.

## 9. Git commit log

| # | Commit message | What it contained |
|---|---|---|
| 1 | `docs: add README and V1 database schema for MVP` | README, V1 schema design |
| 2 | `feat: initialize Spring Boot project with Flyway and MySQL schema` | Spring Boot project, `application.yml`, `V1__init.sql`, tables created |
| 3 | `feat: add security baseline, global error format and health endpoint` | Step 1 foundation files |
| 4 | `docs: add project context file` | the first version of this file |
| 5 | `feat: add User entity and repository` | Step 2: `User`, enums, `UserRepository`, UTC setting in `application.yml` |
| 6 | `feat: add user registration endpoint` | Step 3: register endpoint, BCrypt `PasswordConfig`, DTOs, service, controller |
| 7 | `docs: update project context` | this file after Step 3 |
| 8 | `feat: add login endpoint with JWT access token and refresh token` | Step 4: JJWT dependencies, `app.jwt` config, `JwtService`, refresh token entity/repo/service, login DTOs, `AuthService.login`, `/auth/login` |
| 9 | `feat: add JWT authentication filter and protected /me endpoint` | Step 5: `JwtAuthFilter`, `JwtService.parseToken`, `SecurityConfig` (filter + 401 entry point), `UserController` `/me` |
| 10 | `feat: add refresh token rotation and logout endpoints` | Step 6: `RefreshRequest`, `RefreshTokenService.consume/revoke`, `AuthService.refresh/logout`, `/auth/refresh`, `/auth/logout` |
| 11 | `docs: update project context after auth completion` | this file after Steps 4 to 6 |

Commit style: Conventional Commits (`feat:`, `fix:`, `docs:`, `refactor:`, `test:`, `chore:`), one logical change per commit.

## 10. Key decisions so far

- Simple email+password auth only; no Google/social login. Anyone can self-register.
- Group creator is ADMIN and adds members; no separate global role needed for that.
- Flyway owns the schema; Hibernate only validates.
- Balances are computed, never stored.
- Void instead of delete; audit log is append-only.
- Requirements stay lightweight: build MVP, then improve one problem at a time.
- Passwords: min 8, max 72 characters (BCrypt limit). Emails are trimmed and lowercased before saving and before login lookup.
- Registration does not write to `audit_log` yet (audit is added later across all features). Never log passwords.
- Test users can be deleted from `users` freely during development; delete their `refresh_tokens` rows first (foreign key).
- Dummy/test data: insert with manual SQL (MySQL Workbench or a VS Code MySQL extension), **never in a Flyway migration**. Register one user through the API, then reuse that user's `password_hash` for all dummy users. Set `created_at`/`updated_at` manually (e.g. `NOW(6) - INTERVAL ...`), because SQL inserts skip `@PrePersist`. Dummy users bypass app logic and audit, so test audit features through the API.
- Login returns the same `401 "Invalid email or password"` for unknown email, wrong password and DISABLED user (no account enumeration).
- Refresh token is a random string, not a JWT; only its SHA-256 hash is stored, so a DB leak gives no usable tokens.
- One user can have many active refresh tokens (one per device/session). Login does not revoke older ones. Logout revokes only the token sent.
- Access tokens cannot be revoked early: after logout a copied access token works until it expires (max 15 min). Accepted trade-off of stateless JWT. Do not add a DB check per request.
- Reusing an already revoked refresh token just returns 401 (no theft detection in MVP; possible later improvement).
- Logout is idempotent: always 204, even for unknown or already revoked tokens.
- Disabled users are blocked at login, at refresh, and at `/me` (user is reloaded from DB there), even with a still-valid access token.
- 401 = not logged in or invalid token; 403 = logged in but not allowed (will be used for group role checks).
- Frontend plan: it refreshes automatically on a 401 and deletes tokens on logout. Where to store tokens (memory, localStorage or cookies) is decided when React is built.

## 11. How to update this file

At the end of each work session, the AI must output the **complete updated file**, changing only:
1. `Last updated` date
2. Section 8 checkboxes and "Current step / next action"
3. Section 9: append new commits (message + what it contained)
4. Section 7 only if a new Flyway migration was added (list it, e.g. `V2__add_x.sql`)
5. Section 10: append new decisions
6. Section 3 only if a version or the `application.yml` content changed
7. Section 4 "Current code structure and endpoints" when files or endpoints are added

Keep it concise and **under 250 lines**. The owner replaces the file in the repo root and commits it.