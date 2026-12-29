# PROJECT_CONTEXT.md — Split Ledger

> **AI model: read this fully before answering.** It is the complete handover. Do not ask the owner to repeat anything here. Follow section 2 strictly. At the end of a work session, output this whole file updated (section 11).

Last updated: 2026-12-29

## 1. Project

A group expense splitter (like Splitwise) with a **secure, audited ledger**: who paid, who owes, who changed what, and when.

- The owner's **only resume project**, built for interviews, **not for real users**.
- Priorities in order: **authentication, authorization, auditing**.
- Repo `split_ledger` (local folder `split-ledger`, backend in `split-ledger/backend`)
- INR only. Money is integer **paise**, never float.

## 2. Working agreements

- **Do not overcomplicate.** Limit features. Simple, standard, explainable in an interview.
- **Very short, to-the-point answers.**
- Owner is a student learning to **think like an engineer**: explain why, suggest better approaches, point out mistakes.
- **Discuss and brainstorm a new feature (UX, rules) before building it.** If only brainstorming, do not push code.
- One small step at a time → test hard in Postman → commit → next step.
- When building, give: exact file paths, full code, Postman tests (method, URL, token, body, expected status), commit message.
- Ask for existing code before changing a file you have not seen.
- Owner uses **Windows PowerShell, VS Code, Postman**.
- MVP first. Fix edge cases that break **money or security**; list the rest as known limitations.
- **Max 10 tables.** MVP schema (8 tables) is **frozen**. Any change is a new `V2__...sql`; never edit `V1`.
- Do not claim something is built unless ticked in section 7.

## 3. Stack

- Java 25.0.5 LTS, Maven (`mvnw`), Spring Boot 4.2.1
- MySQL 8.0.46 (local, database `split_ledger`, user `root`), Flyway (`flyway-core`, `flyway-mysql`)
- Spring Web, Security, Data JPA (`ddl-auto: validate`), Validation, Actuator
- JJWT `0.13.0`, Jackson 3 (`JsonMapper`)
- React frontend (after backend MVP)
- Config in `application.yml`: datasource, `hibernate.jdbc.time_zone: UTC`, `app.jwt.secret`, `access-token-minutes: 15`, `refresh-token-days: 7`
- Env vars, never committed: `DB_PASSWORD`, `JWT_SECRET` (at least 32 bytes)

```powershell
$env:DB_PASSWORD="your_mysql_password"
$env:JWT_SECRET = [Convert]::ToBase64String((1..48 | ForEach-Object { Get-Random -Maximum 256 }))
.\mvnw spring-boot:run
```

## 4. Architecture

- Base package `com.splitledger.split_ledger`, **package by feature**: `auth/ user/ group/ expense/ audit/ common/ config/`
- API prefix `/api/v1`, server `http://localhost:8080`
- DTOs (Java `record`s) for all input/output. Never return entities.
- Errors: `ApiException(HttpStatus, message)` → `GlobalExceptionHandler` → `ApiError`. The handler also covers validation errors (400) and `DataIntegrityViolationException` (409).
- Stateless security, everything locked except `/health` and `/auth/**`. **401** = not logged in, **403** = not allowed.
- Permission checks live in the **service layer**.
- UTC everywhere: DB `DATETIME(6)`, Java `Instant`. Ids are `Long`.

### Built

- `auth/`: `AuthController`, `AuthService`, `JwtService`, `JwtAuthFilter` (principal is the `Long` user id), `RefreshToken`, `RefreshTokenRepository`, `RefreshTokenService`, request/response DTOs
- `user/`: `User`, `UserStatus`, `SystemRole`, `UserRepository` (`findByEmail`, `existsByEmail`), `UserResponse`, `UserController`
- `audit/`: `AuditAction`, `AuditLog` (immutable), `AuditLogRepository` (save only), `AuditService`
- `group/`: `ExpenseGroup` (`delete`), `GroupMember` (`@EmbeddedId GroupMemberId`, `rejoin`, `leave`, `isActive`), `GroupRole`, `ExpenseGroupRepository`, `GroupMemberRepository` (`findMyGroups`, `findActiveMembership`, `findActiveMembers`, `findActiveUserIds`), `GroupService` (`create`, `myGroups`, `details`, `addMember`, `removeMember`, `deleteGroup`, private `requireActiveUser`, `requireMember`), `GroupController`, `CreateGroupRequest`, `AddMemberRequest`, `GroupResponse`, `GroupDetailResponse`, `GroupMemberResponse`
- `expense/`: `Expense`, `ExpenseSplit`, `ExpenseSplitId`, `ExpenseRepository`, `ExpenseSplitRepository`, `CreateExpenseRequest`, `ExpenseResponse`, `ExpenseService` (`add`), `ExpenseController`
- `common/`, `config/` (`SecurityConfig`, `PasswordConfig`), `HealthController`

| Endpoint | Auth | Result |
|---|---|---|
| `GET /health` | open | 200 |
| `POST /auth/register` | open | 201 / 409 / 400 |
| `POST /auth/login` | open | 200 access + refresh token / 401 / 400 |
| `POST /auth/refresh` | open (token in body) | 200 new pair / 401 / 400 |
| `POST /auth/logout` | open (token in body) | 204 always |
| `GET /me` | Bearer | 200 / 401 |
| `POST /groups` | Bearer | 201, creator is ADMIN / 400 / 401 |
| `GET /groups` | Bearer | 200 my active groups / 401 |
| `GET /groups/{id}` | active member | 200 with members / 401 / 403 |
| `POST /groups/{id}/members` | owner | 201 / 400 / 401 / 403 / 404 / 409 |
| `DELETE /groups/{id}/members/{userId}` | owner removes, member leaves | 204 / 401 / 403 / 404 / 409 |
| `DELETE /groups/{id}` | owner | 204 (soft delete) / 401 / 403 |
| `POST /groups/{id}/expenses` | active member | 201 / 400 / 401 / 403 |

### Auth design
- Access token: JWT HS256, 15 min, claims `sub` (user id), `role` (system role). Not revocable early (accepted).
- Refresh token: random string, 7 days, only SHA-256 hash stored, rotated on each use. Logout revokes only the token sent.
- Passwords: BCrypt, 8 to 72 characters. Emails trimmed and lowercased.
- Same 401 for unknown email, wrong password and disabled user.

### Audit design
- Call `auditService.log(actorId, groupId, action, entityType, entityId, oldValue, newValue)` **explicitly** from services (no AOP).
- Runs in the **same transaction** as the change (`Propagation.MANDATORY`), so callers need `@Transactional`.
- Audit every **state change**. Never audit GET reads, token refresh or validation errors.
- **Failed logins are not audited** (decided).
- Never store passwords, hashes or tokens. `audit_log` is insert-only.
- Now audited: `USER_REGISTERED`, `USER_LOGGED_IN`, `USER_LOGGED_OUT`, `GROUP_CREATED`, `GROUP_MEMBER_ADDED`, `GROUP_MEMBER_REMOVED`, `GROUP_MEMBER_LEFT`, `GROUP_DELETED`, `EXPENSE_ADDED`
- **Every new feature must add its audit calls as part of being done.**

## 5. Scope

**MVP**
1. Register, login, JWT + refresh, logout
2. Groups: create, list, view, add/remove members, leave, delete (soft)
3. Expenses with equal split (extra paise go to first members)
4. Balances: computed from expenses, splits and settlements, **never stored**
5. Settlements (one-sided record, no confirmation)
6. Audit log of state changes
7. Void instead of delete
8. Simple React frontend

**After MVP (only if time):** Testcontainers tests, login rate limiting, README diagram, debt simplification.

**Not planned in MVP:** invitations, ownership transfer, exact/percent splits, multi-currency, notifications, expense editing, unregistered members, email verification, social login, receipt scan, UPI import, token theft detection, log out all devices.

## 6. Database (`V1__init.sql` is the source of truth)

| Table | Key columns |
|---|---|
| `users` | id, name, email (unique), password_hash, status (ACTIVE/DISABLED), system_role (USER/PLATFORM_ADMIN), created_at, updated_at |
| `expense_groups` | id, name (120), created_by, created_at, deleted_at (`groups` is reserved) |
| `group_members` | PK (group_id, user_id), role (ADMIN/MEMBER), joined_at, left_at |
| `expenses` | id, group_id, paid_by, amount_paise, description, expense_date, created_by, created_at, updated_at, voided_at, version |
| `expense_splits` | PK (expense_id, user_id), share_paise |
| `settlements` | id, group_id, paid_by, paid_to, amount_paise, created_at, voided_at |
| `audit_log` | id, actor_id, group_id, action, entity_type, entity_id, old_value, new_value, ip_address, created_at |
| `refresh_tokens` | id, user_id, token_hash, expires_at, revoked_at, created_at |

No `ON DELETE CASCADE`. Dummy data: manual SQL only, never in Flyway.

## 7. Status

- [x] Setup, Flyway `V1`, error format, security baseline, health
- [x] Register, login, JWT filter, `/me`, refresh, logout (tested)
- [x] Audit module + audit of register, login, logout (basic test; fuller audit testing later)
- [x] Groups step 1: create + list my groups (tested)
- [x] Groups step 2: group details with membership check (tested, including non-owner MEMBER)
- [x] Groups step 3: add member (tested)
- [x] Groups step 4: remove member / leave (tested, committed)
- [x] Groups step 5: delete group (tested, committed)
- [x] Expenses step 1: add expense with equal split (tested, committed)
- [ ] **List expenses (NEXT)**
- [ ] Void expense
- [ ] Balances
- [ ] Settlements
- [ ] Block leave/remove/group delete on non-zero balance
- [ ] Activity log endpoint
- [ ] CORS for React
- [ ] React frontend

**Known limitations:** an owner can learn whether an email is registered. Any database constraint failure returns a generic 409. Sending the same add-expense request twice creates two expenses (frontend disables the button). Until the balance check is built, members with debts can leave.

## 8. Groups rules (agreed with owner; may change in v2)

- One owner per group (the creator, role `ADMIN`). No ownership transfer.
- Owner adds and removes members and deletes the group. Owner **cannot leave**, even when alone (delete the group instead).
- Owner can delete a group that still has members.
- Members can view everything in their own group (name, email, role of members) and can leave.
- Active member means `left_at IS NULL` and group `deleted_at IS NULL`.
- Missing group, deleted group and non-member all return the same 403.
- Group roles are read from the DB on every request, not stored in the JWT. `PLATFORM_ADMIN` has no special group access.
- Delete group = set `deleted_at`. Leave/remove = set `left_at`. History stays.
- Adding a former member reactivates the old row as `MEMBER` with a new `joined_at`.
- Once expenses exist: no leave/remove with a non-zero balance; no group delete until all balances are zero. **The leave/remove check must be added with expenses.**

## 9. Later design (proposed)

- **Agreed and built:** any active member can add; `paidBy` can be any active member (default: caller); equal split only; `participantIds` defaults to all active members; extra paise go to the lowest user ids; `expenseDate` defaults to today (Asia/Kolkata).
- `amountPaise` is a positive whole number, up to 9 digits.
- Agreed, not built: expense creator or owner can void.
- Fix a wrong entry by **void + re-add**; voided entries stay visible. Past settlements are not changed.
- Money checks: splits sum to amount, no double submit, no voiding twice.
- Expense form: description and amount; defaults are paid by me, today, equal split.
- Frontend: Login, Register, **My Groups**, **Group page** (tabs: Expenses, Balances, Members, Activity). Add actions are popups.
- Activity tab needs `GET /groups/{id}/activity` (members only, never expose `ip_address`).

## 10. Commits (Conventional Commits, one logical change each)

1. Done: README + schema, project setup, security baseline, user entity, register, login, JWT filter + `/me`, refresh + logout, context docs
2. `feat: add audit log module and audit auth events`
3. `feat: add create and list groups`
4. `feat: add group details with membership check`
5. `docs: update project context after group details`
6. `feat: add member to group by email`
7. `docs: update project context after add member`
8. `feat: add remove member and leave group`
9. `feat: add soft delete group`
10. `docs: update project context after delete group`
11. `feat: add expense with equal split`
12. `docs: update project context after add expense` (this file)

## 11. Updating this file

Update the date, sections 4, 7, 8 and 10, and add new decisions where they belong. Keep it **under 200 lines** and remove outdated detail. The owner replaces the file in the repo root and commits it.