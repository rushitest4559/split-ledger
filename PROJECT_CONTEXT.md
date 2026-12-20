# PROJECT_CONTEXT.md — Split Ledger

> **For any AI model reading this:** this file is the full handover for the project. Read it completely before answering. Do not ask the owner to re-explain anything covered here. Follow "Working agreements" strictly. At the end of every work session, output an updated version of this whole file (see "How to update this file").

Last updated: 2026-12-20

---

## 1. What this project is

**Split Ledger** is a group expense tracker (like Splitwise) with a secure, fully audited ledger: every rupee is traceable — who paid, who owes, who changed what, and when.

It is the owner's **only resume project**, so quality matters more than feature count. Priorities: **authentication, authorization, auditing** (in that order).

- Repo name: `split_ledger` (local folder: `split-ledger`)
- Currency: INR only. Money is stored as integer **paise** (never float).

## 2. Working agreements (how to help the owner)

- Owner is a student building this to learn. Wants to **learn to think like an engineer**, not just copy code.
- **Answers must be very short and to the point.** No long essays. For "what does this do?" questions, give a few lines per file.
- Work **step by step**: one small step, owner tests it hard in Postman, then a clear git commit, then the next step.
- Always give: exact file paths, full code, how to test, and the git commit message.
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
| Spring Boot | latest stable at project creation; exact version is in `pom.xml` (owner: paste it here) |
| Database | MySQL 8.0.46 (local, database name `split_ledger`, user `root`) |
| Migrations | Flyway (`flyway-core` + `flyway-mysql`) |
| Config format | `application.yml` (not properties) |
| ORM | Spring Data JPA, `ddl-auto: validate` (Flyway owns the schema) |
| Frontend | React (to be built after backend MVP) |
| API testing | Postman |

Dependencies: Spring Web, Spring Security, Spring Data JPA, Validation, MySQL Driver, Flyway (+ `flyway-mysql`), Actuator. **JWT library still to be added in Step 4.**

Server: `http://localhost:8080` (default port). DB password comes from env var `DB_PASSWORD` (never committed). Run locally:

```powershell
$env:DB_PASSWORD="your_mysql_password"
.\mvnw spring-boot:run
```

Current `application.yml` (UTC setting must be under `jpa.properties.hibernate`, not `jpa.hibernate`):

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
      hibernate:
        jdbc:
          time_zone: UTC
  flyway:
    enabled: true
```

## 4. Architecture conventions

- Base package: `com.splitledger.split_ledger`
- **Package by feature**: `auth/`, `user/`, `group/`, `expense/`, `audit/`, plus `common/` and `config/`. Each feature holds its own controller, service, repository, entity, DTOs.
- **DTOs for all API input/output.** Entities are never returned to clients (prevents leaking `password_hash`). Request DTOs and responses are Java `record`s.
- API prefix: `/api/v1`
- One global error format (`ApiError`: status, error, message, timestamp) via `GlobalExceptionHandler`; business errors thrown as `ApiException(HttpStatus, message)` (in `common/`).
- Security: **stateless, everything locked unless explicitly opened**. Currently open: `/api/v1/health`, `/api/v1/auth/**`.
- Soft delete / void instead of hard delete for financial data.
- All timestamps UTC. DB columns are `DATETIME(6)`; Java fields are `Instant`. Entities fill `created_at`/`updated_at` with `@PrePersist`/`@PreUpdate` (so raw SQL inserts must set them manually).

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

**Not in MVP (later):** group invitations table, exact/percent splits, multi-currency, debt simplification, notifications, expense edit history UI, placeholder (non-registered) members, email verification, rate limiting, Testcontainers test suite (planned as resume highlight), mapping validation (400) errors to `ApiError`.

## 6. Authorization model

Two separate role types. The same person can be ADMIN in one group and MEMBER in another.
- **System role** (`users.system_role`): `USER`, `PLATFORM_ADMIN` (support/audit only; rarely used). Almost everyone is `USER`. Implemented in the `User` entity.
- **Group role** (`group_members.role`): `ADMIN`, `MEMBER`. **Not built yet** (Groups step).
- Core rule: every group request checks "is this user an active member (`left_at IS NULL`) of this group, with the needed role?"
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
- [x] Step 1 — Foundation: `ApiError`, `ApiException`, `GlobalExceptionHandler`, `SecurityConfig`, `HealthController` (`GET /api/v1/health` = 200, other paths = 401)
- [x] Step 2 — `User` entity (+ `UserStatus`, `SystemRole` enums) and `UserRepository` (`findByEmail`, `existsByEmail`); app starts with Hibernate schema validation passing
- [x] Step 3 — `POST /api/v1/auth/register`: `PasswordConfig` (BCrypt bean), `RegisterRequest`, `UserResponse`, `AuthService`, `AuthController`. Tested in Postman: 201 on valid, 409 on duplicate (email is trimmed + lowercased), 400 on bad email / short password / empty name; hash starts with `$2a$`
- [ ] Step 4 — `POST /api/v1/auth/login` (access + refresh token; add JWT library; token settings in `application.yml`)
- [ ] Step 5 — JWT filter + protected `GET /api/v1/me`
- [ ] Step 6 — `POST /api/v1/auth/refresh` and `/logout`
- [ ] Groups + members + group-role authorization
- [ ] Expenses + equal splits
- [ ] Balances
- [ ] Settlements
- [ ] Audit log wired across all features
- [ ] React frontend

**Current step / next action:** commit Step 3 (if not yet), then start Step 4 (login + JWT).

**Auth design for Steps 4–6 (agreed):**
- Login: find user by email, check password with BCrypt, return access + refresh token.
- Access token (JWT): **15 minutes**, sent as `Authorization: Bearer ...`, stateless (server stores nothing).
- Refresh token: **7 days**, only its SHA-256 hash is stored in `refresh_tokens`. **Rotation:** each refresh revokes the old token and issues a new one. Logout revokes the refresh token.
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

Commit style: Conventional Commits (`feat:`, `fix:`, `docs:`, `refactor:`, `test:`, `chore:`), one logical change per commit.

## 10. Key decisions so far

- Simple email+password auth only; no Google/social login. Anyone can self-register.
- Group creator is ADMIN and adds members; no separate global role needed for that.
- Flyway owns the schema; Hibernate only validates.
- Balances are computed, never stored.
- Void instead of delete; audit log is append-only.
- Requirements stay lightweight: build MVP, then improve one problem at a time.
- Passwords: min 8, max 72 characters (BCrypt limit). Emails are trimmed and lowercased before saving.
- Registration does not write to `audit_log` yet (audit is added later across all features). Never log passwords.
- Test users can be deleted from `users` freely during development; delete their `refresh_tokens` rows first once those exist (foreign key).
- Dummy/test data: insert with manual SQL (MySQL Workbench or a VS Code MySQL extension), **never in a Flyway migration**. Register one user through the API, then reuse that user's `password_hash` for all dummy users. Set `created_at`/`updated_at` manually (e.g. random past dates with `NOW(6) - INTERVAL ...`), because SQL inserts skip `@PrePersist`. Dummy users bypass app logic and audit, so test audit features through the API.

## 11. How to update this file

At the end of each work session, the AI must output the **complete updated file**, changing only:
1. `Last updated` date
2. Section 8 checkboxes and "Current step / next action"
3. Section 9: append new commits (message + what it contained)
4. Section 7 only if a new Flyway migration was added (list it, e.g. `V2__add_x.sql`)
5. Section 10: append new decisions
6. Section 3 only if a version or the `application.yml` content changed

Keep it concise and **under 200 lines**. The owner replaces the file in the repo root and commits it.