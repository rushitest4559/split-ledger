# Split Ledger

Group expense tracker with a secure, fully audited ledger.

## Stack
Java 25, Spring Boot, MySQL 8, Flyway, React

## MVP Features
- Register / login with JWT + refresh tokens
- Groups with roles: ADMIN, MEMBER
- Add expenses with equal splits (amounts stored in paise)
- Balances: who owes whom
- Settlements between members
- Audit log of every change (who, what, old/new value, when)
- Void instead of delete

## Database
8 tables: users, expense_groups, group_members, expenses,
expense_splits, settlements, audit_log, refresh_tokens.
Schema lives in `src/main/resources/db/migration`.

## Run
1. Create MySQL database `split_ledger`
2. Set DB credentials in `application.yml`
3. `./mvnw spring-boot:run`

## Status
MVP in progress.