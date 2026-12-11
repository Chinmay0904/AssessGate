# AssessGate — Role-Based Assessment & Auto-Grading Engine

A full-stack assessment platform where teachers author timed multiple-choice examinations and students
attempt them under a **server-enforced clock**, receiving an **automatically calculated, immutable result**.

Built with **Java 21, Spring Boot 3.5, Spring MVC, Spring Security, Thymeleaf, JDBC (JdbcTemplate),
PostgreSQL 16+ and Flyway** — no JPA, no Hibernate, no ORM, no client-side scoring.

![Java](https://img.shields.io/badge/Java-21-1E3A8A)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5-2563EB)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16%2B-1E3A8A)
![Tests](https://img.shields.io/badge/tests-130%20automated-16A34A)
![Docker](https://img.shields.io/badge/Docker-ready-2563EB)

### Highlights

- Architected a 2-role (Teacher and Student) assessment platform with role-based access control (RBAC),
  session login authentication and strict server-side input validation.
- Designed a 6-table normalized (3NF) PostgreSQL schema and enforced parameterized queries
  (`PreparedStatement`) to prevent SQL injection and protect score integrity.
- Implemented 8+ modular components covering authentication, quiz administration, timed exam attempts and
  automated result grading.
- Structured the codebase into layered OOP modules and validated reliability with 35+ functional, boundary
  and negative test cases (130 automated tests in this repository).

---

## 1. Project overview

AssessGate separates two roles with different powers:

| | Teacher | Student |
|---|---|---|
| Dashboard | examination/attempt statistics | available exams, in-progress attempts, recent results |
| Examinations | create, edit drafts, publish, archive | browse published exams only |
| Questions | add/edit/delete/reorder, four options, one correct answer | never sees the answer key before submission |
| Attempts | read every attempt of their own examinations | start, resume, answer and submit their own attempts |
| Administration | `/teacher/admin`: provision teacher/student accounts, see platform totals and who attempted | no access |
| Results | marks, percentage, pass/fail, full answer detail | own result and answer review after submission |

Everything is enforced **server-side**: Spring Security rules gate the URL, and every service method
re-checks ownership, status and time before touching the database.

---

## 2. Main features

- **Session-based authentication** (no JWT): BCrypt hashes, session fixation protection, CSRF tokens,
  HttpOnly/SameSite cookies, role-aware redirect after login.
- **Two registration paths, both fixed to their role.** `/register` always creates a STUDENT and
  `/register/teacher` always creates a TEACHER, so the number of teachers is never limited. A `role` form
  parameter is ignored on both; a teacher can also provision either role from the admin panel.
- **Examination builder**: draft → questions (exactly four options, exactly one correct) → publish → archive.
  Publication is rejected by the server unless every structural rule holds.
- **Timed attempt engine**: the start time and expiry live in PostgreSQL; the browser only renders a
  countdown. Refresh, back-button or a tampered JavaScript clock cannot add time.
- **Automatic answer saving** (`fetch` + CSRF header) with restore-on-refresh and safe concurrent handling.
- **Idempotent submission**: repeated submissions never re-grade or mutate a finalized score.
- **Automated grading** in the backend: weighted marks, percentage, pass/fail (configurable threshold,
  default **40%**), correct/incorrect/unanswered counts.
- **Scheduled expiry sweep** (`@Scheduled`) plus lazy expiry checks so abandoned attempts are graded anyway.
- **Database-enforced integrity**: six normalized tables, partial unique indexes, check constraints,
  composite foreign key proving an answer option belongs to its question.
- **Modern Academic UI**: white cards on `#F8FAFC`, navy brand, royal-blue actions, responsive down to
  mobile, keyboard-accessible forms, clear empty/error/success states.

---

## 3. Technology stack

| Layer | Choice |
|---|---|
| Language | Java 21 |
| Framework | Spring Boot 3.5.16, Spring MVC |
| Security | Spring Security 6 (form login, session, CSRF, BCrypt) |
| Persistence | Spring JDBC (`JdbcTemplate`) with parameterized `PreparedStatement`s |
| Validation | Jakarta Bean Validation + service rules + database constraints |
| Database | PostgreSQL 16+ (tested against PostgreSQL 18) |
| Migrations | Flyway |
| Views | Thymeleaf, HTML5, CSS3, vanilla JavaScript |
| Build | Maven (wrapper included) |
| Testing | JUnit 5, Mockito, Spring Boot Test, MockMvc, Testcontainers (optional, Docker required) |
| Deployment | Docker, Docker Compose, GitHub Actions |

---

## 4. Architecture

```
Browser ──HTTP──► Controller ──► Service ──► Repository ──► JDBC ──► PostgreSQL
                      │             │            │
                      │             │            └─ parameterized SQL only
                      │             └─ business rules, ownership, transactions, grading
                      └─ HTTP mapping, DTO binding, view model, flash messages
```

Layered OOP: controllers never contain SQL, repositories never contain business rules, and services never
build HTML. DTOs isolate the web layer from records used by the persistence layer.

```
src/main/java/com/assessify/
├── AssessifyApplication.java
├── config/        SecurityConfig, WebConfig, DatabaseConfig, SchedulingConfig,
│                  AppProperties, ProductionTeacherProvisioner
├── controller/    AuthController, DashboardController, TeacherController,
│                  StudentController, ExamController, ResultController
├── service/       AuthService, UserService, QuizService, QuestionService,
│                  AttemptService, GradingService, ResultService, StudentService,
│                  AttemptExpiryScheduler
├── repository/    UserRepository, QuizRepository, QuestionRepository,
│                  AnswerOptionRepository, AttemptRepository, AttemptAnswerRepository
├── model/         User, Quiz, Question, AnswerOption, ExamAttempt, AttemptAnswer
├── dto/           RegistrationRequest, LoginRequest, QuizRequest, QuestionRequest,
│                  AnswerSaveRequest, ExamSubmissionRequest, ProfileUpdateRequest,
│                  PasswordChangeRequest, ResultResponse, QuizSummary, AttemptSummary,
│                  TeacherDashboard, StudentDashboard, ExamView, AnswerSaveResponse, PageSlice
├── enums/         Role, QuizStatus, AttemptStatus
├── security/      AppUserDetails, AppUserDetailsService, CurrentUser
├── exception/     GlobalExceptionHandler, BusinessException, ResourceNotFoundException,
│                  UnauthorizedAccessException
└── util/          ValidationUtils
```

---

## 5. Database design (exactly six tables)

Migration: [`src/main/resources/db/migration/V1__initial_schema.sql`](src/main/resources/db/migration/V1__initial_schema.sql)

### `users`
Teacher and student accounts. `email` is stored normalized (`lower(email)`) and unique; `password_hash`
holds a BCrypt digest only; `role` is constrained to `TEACHER`/`STUDENT`.

### `quizzes`
Examinations owned by a teacher (`teacher_id` → `users.id`, `ON DELETE RESTRICT`). `status` ∈
`DRAFT | PUBLISHED | ARCHIVED`, with a check that `published_at` is null exactly for drafts.
**No question totals are stored** — counts and max marks are derived with aggregates, keeping the table in 3NF.

### `questions`
Belong to a quiz (`ON DELETE CASCADE` for drafts). `points > 0` check, unique `(quiz_id, position)` for
ordering, and a unique `(quiz_id, id)` used by the composite foreign key below.

### `answer_options`
Four options per question (`position` constrained 1..4, unique per question). A **PostgreSQL partial unique
index** forbids more than one correct option:

```sql
CREATE UNIQUE INDEX uq_answer_options_single_correct
    ON answer_options (question_id) WHERE is_correct;
```

### `exam_attempts`
One row per attempt. Server generated `started_at`/`expires_at` (`expires_at > started_at`), attempt numbering
unique per student and quiz, and a second partial unique index preventing two live attempts:

```sql
CREATE UNIQUE INDEX uq_exam_attempts_single_active
    ON exam_attempts (quiz_id, student_id) WHERE status = 'IN_PROGRESS';
```

### `attempt_answers`
Saved selections plus grading output. One row per question per attempt. The composite foreign key

```sql
FOREIGN KEY (question_id, selected_option_id) REFERENCES answer_options (question_id, id)
```

makes it impossible to store an option that does not belong to the answered question.

### Relationship diagram

```mermaid
erDiagram
    users ||--o{ quizzes : "teaches"
    users ||--o{ exam_attempts : "attempts"
    quizzes ||--o{ questions : "contains"
    quizzes ||--o{ exam_attempts : "is attempted in"
    questions ||--o{ answer_options : "offers"
    exam_attempts ||--o{ attempt_answers : "records"
    questions ||--o{ attempt_answers : "is answered by"

    users {
        bigserial id PK
        varchar full_name
        varchar email UK
        varchar password_hash
        varchar role
        boolean enabled
        timestamptz created_at
        timestamptz updated_at
    }
    quizzes {
        bigserial id PK
        bigint teacher_id FK
        varchar title
        varchar description
        int duration_minutes
        int max_attempts
        varchar status
        timestamptz created_at
        timestamptz updated_at
        timestamptz published_at
    }
    questions {
        bigserial id PK
        bigint quiz_id FK
        varchar question_text
        int position
        numeric points
        timestamptz created_at
    }
    answer_options {
        bigserial id PK
        bigint question_id FK
        varchar option_text
        int position
        boolean is_correct
    }
    exam_attempts {
        bigserial id PK
        bigint quiz_id FK
        bigint student_id FK
        int attempt_number
        varchar status
        timestamptz started_at
        timestamptz expires_at
        timestamptz submitted_at
        numeric score
        numeric max_score
    }
    attempt_answers {
        bigserial id PK
        bigint attempt_id FK
        bigint question_id FK
        bigint selected_option_id FK
        boolean is_correct
        numeric awarded_points
        timestamptz answered_at
    }
```

**Delete behaviour:** deleting a *draft* question removes its options (cascade); deleting a quiz with
attempts is refused (`RESTRICT`); deleting a question that already has saved answers is refused in the
service and by `RESTRICT` in the schema. Examination history is never silently destroyed.

**Transaction boundaries:** starting an attempt (quiz row lock + attempt insert), publishing, question
re-ordering, answer autosave (row lock + upsert) and grading/finalization all run in a single transaction.

---

## 6. Application screens

Screenshots live in [`docs/screenshots/`](docs/screenshots). The folder guide lists the shot list; a file
saved with the expected name (for example `01-landing.png`) appears in the tables below.

| Landing page | Student examinations |
|---|---|
| ![Landing page with hero statistics](docs/screenshots/01-landing.png) | ![Exam cards with branch badges](docs/screenshots/03-student-exams.png) |

| Active attempt: timer and palette | Graded result |
|---|---|
| ![Timed attempt with question palette](docs/screenshots/05-exam-running.png) | ![Score summary card](docs/screenshots/06-result.png) |

To review the interface locally, run the application and open <http://localhost:8080>:

```bash
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

Create a student or teacher account at `/register` or `/register/teacher` and walk the two workflows in
sections 7 and 8. The screens are:

| Area | Routes |
|---|---|
| Public | `/` landing, `/login`, `/register`, `/register/teacher`, access-denied and error pages |
| Teacher | `/teacher/dashboard`, `/teacher/quizzes`, `/teacher/quizzes/new`, `/teacher/quizzes/{id}/questions`, `/teacher/quizzes/{id}/preview`, `/teacher/quizzes/{id}/attempts`, `/teacher/attempts/{id}` |
| Student | `/student/dashboard`, `/student/exams`, `/student/exams/{id}/instructions`, `/student/attempts/{id}` (exam with timer), `/student/attempts/{id}/result`, `/student/attempts/{id}/review`, `/student/profile` |

The interface uses the Modern Academic palette (`#F8FAFC` background, `#1E3A8A` brand, `#2563EB` actions,
`#16A34A` success, `#DC2626` error) and is responsive for desktop, tablet and mobile.

---

## 7. Teacher workflow

1. Sign in → `/teacher/dashboard` shows live counts (examinations by status, attempts, graded attempts) and
   recent activity, all from SQL aggregates.
2. **New examination** → title, description, duration (1–480 min), maximum attempts (1–10) → saved as `DRAFT`.
3. **Questions** → add a question with four options, mark the correct one, set marks. Reorder with ↑/↓.
4. **Preview** → teacher-only view with the answer key and a live list of blocking problems.
5. **Publish** → the server validates: at least one question, four non-empty options each, exactly one
   correct option, positive marks, and a **total of at least 10 marks** for the examination. Publishing
   locks the questions.
6. **Results** → `/teacher/quizzes/{id}/attempts` lists every attempt with student name, timestamps, marks,
   percentage and pass/fail; the detail page shows each question, the student's answer and the correct one.
7. **Archive** → no new attempts, history preserved.
8. **Admin** (`/teacher/admin`) → platform totals, a **student performance** table (attempts, examinations
   attempted, average score, and who has not attempted yet), the full account list, a form that provisions
   new teacher or student accounts, and a **password reset** for any account (BCrypt-hashed, validated
   server-side). This is how a second teacher gets access and how a locked-out user is recovered without
   touching the database. New teachers can also register themselves at `/register/teacher`.

## 8. Student workflow

1. Register (name, email, password) → sign in.
2. `/student/dashboard` lists published examinations, in-progress attempts and recent results.
3. Instructions page: duration, question count, total marks, attempts used/allowed, the rules.
4. **Start examination** → the server creates the attempt (`IN_PROGRESS`), stores `started_at` and
   `expires_at = started_at + duration`, then redirects to the exam interface.
5. Answer questions; each selection is posted to `/student/attempts/{id}/answers` and stored in PostgreSQL.
   The question palette shows answered/unanswered, and the countdown uses the server expiry.
6. Submit (with a confirmation dialog showing answered/unanswered counts) or let the timer expire — both
   paths grade on the server and redirect to the result.
7. Result page: marks, maximum, percentage, pass/fail, counts; review page: each question, own answer and
   the correct answer.

---

## 9. Authentication and RBAC

```mermaid
sequenceDiagram
    participant B as Browser
    participant S as Spring Security
    participant C as AuthController
    participant D as PostgreSQL
    B->>S: POST /login (email, password, CSRF)
    S->>D: SELECT ... WHERE email = ? (parameterized)
    D-->>S: BCrypt hash
    S->>S: BCrypt.matches() + session fixation protection
    S-->>B: session cookie (HttpOnly, SameSite=Lax) → /dashboard
```

- `POST /register` is bound to `RegistrationRequest` and hard-codes `Role.STUDENT`; `POST /register/teacher`
  uses the same validated payload but hard-codes `Role.TEACHER`. A `role` form field is silently ignored on
  both endpoints (verified by tests), so the endpoint alone decides the role.
- URL rules: `/teacher/**` requires `ROLE_TEACHER`, `/student/**` requires `ROLE_STUDENT`; everything else needs
  an authenticated session. Hiding a link is never the protection.
- Ownership is re-checked in services (`UnauthorizedAccessException` → 403 page): a teacher can only touch
  their own quizzes/attempts; a student can only read their own attempts and results.
- Unpublished/archived quizzes return **404** to students so drafts are not even revealed.
- Sessions: `migrateSession()` fixation protection, 45-minute timeout, HttpOnly + SameSite=Lax cookie, and
  `SESSION_COOKIE_SECURE=true` for HTTPS deployments. Logout invalidates the session and deletes the cookie.
- Every state-changing form carries a CSRF token; the AJAX answer save sends the token as a header.

### Teacher account provisioning

| Environment | Mechanism |
|---|---|
| Any | Self-service at `/register/teacher`, or the "Create an account" form in `/teacher/admin` (a teacher can add further teachers). |
| Production (`prod` profile) | `ProductionTeacherProvisioner` creates one teacher from `ASSESSIFY_BOOTSTRAP_TEACHER_EMAIL` / `_PASSWORD` if set, and logs only that it happened. Nothing is seeded when the variables are absent. |

The database starts empty: the first account is created through the public registration form, and that
teacher can then create students and further teachers from the admin panel.

---

## 10. Auto-grading

`GradingService.grade(attemptId, targetStatus)` is the only producer of scores:

1. `SELECT … FOR UPDATE` the attempt row (serializes concurrent submissions).
2. Return the stored result immediately if the attempt is already finalized (idempotency).
3. Load the questions and the correct option ids of the quiz **from the database**.
4. For each question: `awarded = (selectedOptionId == correctOptionId) ? points : 0`.
5. Persist per-question verdicts (`is_correct`, `awarded_points`), including rows for unanswered questions.
6. `UPDATE exam_attempts SET status, submitted_at, score, max_score WHERE id = ? AND status = 'IN_PROGRESS'`.
   If another request already finalized it, the guard updates 0 rows and the stored score is returned.
7. `ResultService` derives percentage and pass/fail from the stored totals.

Worked example (used by a test):

| Question | Marks | Student answer | Correct answer | Awarded |
|---|---:|---|---|---:|
| Q1 | 2 | A | A | 2 |
| Q2 | 2 | B | C | 0 |
| Q3 | 3 | D | D | 3 |
| Q4 | 3 | — | B | 0 |
| **Total** | **10** | | | **5 (50%)** |

Score integrity: `is_correct`, `awarded_points`, `score`, `max_score` and `percentage` are never read from
requests. `AnswerSaveRequest` only has `questionId` and `optionId`; unknown JSON properties are ignored, so a
forged `{"score": 10}` changes nothing (covered by a test). Teachers have no endpoint that edits a score.

---

## 11. Security features

1. BCrypt password hashing (strength 10) — plain text is never stored or logged.
2. Spring Security authentication with a database-backed `UserDetailsService`.
3. Session-based authorization, no JWT, no client-trusted identity.
4. Role restrictions for both URL trees.
5. CSRF protection on every form and on the answer autosave header.
6. Parameterized JDBC everywhere; no string concatenation of user input (the only dynamic SQL is a generated
   placeholder list for an `IN (...)` clause, built from a count, never from values).
7. Bean Validation + service rules + database constraints (defence in depth).
8. Ownership checks on every teacher and student resource (IDOR protection).
9. Secure cookie configuration (`HttpOnly`, `SameSite=Lax`, `Secure` switchable by environment).
10. Central exception handling that never exposes SQL, stack traces or credentials.
11. DTO-based binding prevents mass assignment (no `role`, `score` or `id` fields to abuse).
12. Answer keys are absent from the exam HTML and API; they are only joined after finalization, for the owner
    or the owning teacher.
13. Failed logins return the same generic message whether or not the email exists.
14. Unpublished examinations return 404 rather than 403, so their existence is not leaked.

---

## 12. Project folder structure

```
.
├── .github/workflows/ci.yml
├── .mvn/wrapper/maven-wrapper.properties
├── Dockerfile
├── docker-compose.yml
├── .env.example
├── .gitignore
├── mvnw
├── mvnw.cmd
├── pom.xml
├── README.md
└── src
    ├── main
    │   ├── java/com/assessify/…            (layered packages, see section 4)
    │   └── resources
    │       ├── application.yml
    │       ├── db/migration/V1__initial_schema.sql
    │       ├── static/css/app.css
    │       ├── static/js/app.js, exam.js
    │       └── templates/…                 (20 Thymeleaf pages + layout fragments)
    └── test
        ├── java/com/assessify/…            (unit, integration, web, constraint tests)
        └── resources/application-test.yml
```

---

## 13. Prerequisites

- JDK 21
- Docker + Docker Compose (recommended), or a local PostgreSQL 16+
- Nothing else — the Maven wrapper downloads Maven on first use

---

## 14. Local installation

### Option A — using your own PostgreSQL

```bash
# 1. create the database and user
psql -U postgres -c "CREATE USER assessify_user WITH PASSWORD 'change_this_password';"
psql -U postgres -c "CREATE DATABASE assessify_db OWNER assessify_user;"

# 2. export configuration (PowerShell: $env:DB_PASSWORD="…")
export DB_HOST=localhost DB_PORT=5432 DB_NAME=assessify_db
export DB_USERNAME=assessify_user DB_PASSWORD=change_this_password
export APP_PROFILE=dev

# 3. run (Flyway creates the schema automatically)
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

Open **http://localhost:8080**.

### Option B — everything with Docker Compose

```bash
cp .env.example .env          # then edit DB_PASSWORD (and the bootstrap teacher credentials)
docker compose up --build
```

- Application: **http://localhost:8080**
- PostgreSQL (host port): **localhost:5432** (`DB_HOST_PORT` to change)
- Data is kept in the `assessify-pgdata` volume; `docker compose down -v` removes it.

---

### Running the project from any IDE

The project is a plain Maven build with an embedded Tomcat, so no application server and no plugin is
required — every IDE below just needs **JDK 21** and a reachable PostgreSQL.

**Before the IDE steps:** PostgreSQL must exist with the database and user from Option A above (or start
only the database container: `docker compose up -d postgres`). Flyway creates and migrates the tables on
first run, so an empty database is enough.

#### IntelliJ IDEA

1. **File → Open** and pick the project folder (the `pom.xml` is detected and the Maven project imports).
2. **File → Project Structure → Project**: SDK = **21** (download it from the dropdown if absent), language
   level **21**.
3. If the Maven tool window shows unresolved dependencies: right-click `pom.xml` → **Maven → Reload project**.
4. **Run → Edit Configurations → + → Application**
   - Name: `AssessGate`
   - Main class: `com.assessify.AssessifyApplication`
   - Environment variables:
     `DB_HOST=localhost;DB_PORT=5432;DB_NAME=assessify_db;DB_USERNAME=assessify_user;DB_PASSWORD=<your password>;SPRING_PROFILES_ACTIVE=dev`
5. Run it, then open <http://localhost:8080> and register the first account at `/register/teacher`.
6. Tests: right-click `src/test/java` → **Run 'All tests'**. Add `TEST_DB_PORT` / `TEST_DB_PASSWORD` to the
   run configuration, or copy the same environment variables and point `DB_NAME` at `assessify_test`.

#### Eclipse (or Spring Tools 4)

1. **File → Import → Maven → Existing Maven Projects**, choose the project root, **Finish**.
2. Right-click the project → **Properties → Java Build Path → Libraries**: make sure the JRE is **Java 21**.
   If not, **Properties → Java Compiler** → enable project-specific settings → **21**.
3. **Run → Run Configurations → Java Application** → new configuration
   - Project: `assessify`, Main class: `com.assessify.AssessifyApplication`
   - **Environment** tab: add the same `DB_*` variables plus `SPRING_PROFILES_ACTIVE=dev`
4. Run, then open <http://localhost:8080>. (With Spring Tools 4 installed you can also use
   *Run As → Spring Boot App*.)
5. Tests: right-click `src/test/java` → **Run As → JUnit Test**.

#### VS Code

1. Install the **Extension Pack for Java** (it pulls in Maven support).
2. **File → Open Folder** → the project root; wait for *Java: Importing Maven project* to finish.
   If the JDK is not 21: **Ctrl+Shift+P → Java: Configure Java Runtime** and select JDK 21.
3. Create `.vscode/launch.json`:

   ```json
   {
     "version": "0.2.0",
     "configurations": [
       {
         "type": "java",
         "name": "AssessGate",
         "request": "launch",
         "mainClass": "com.assessify.AssessifyApplication",
         "projectName": "assessify",
         "env": {
           "DB_HOST": "localhost",
           "DB_PORT": "5432",
           "DB_NAME": "assessify_db",
           "DB_USERNAME": "assessify_user",
           "DB_PASSWORD": "your-password",
           "SPRING_PROFILES_ACTIVE": "dev"
         }
       }
     ]
   }
   ```

4. **Run and Debug → AssessGate**, then open <http://localhost:8080>.
5. Tests: the **Testing** side bar lists the JUnit classes; run any of them there.

#### Common gotchas

| Symptom | Cause and fix |
|---|---|
| `Unsupported class file major version` or build error at 26 | The IDE is using a newer JDK. Set the project SDK/runtime to **21**. |
| `Connection to localhost:5432 refused` | PostgreSQL is not running, or the port differs — set `DB_PORT`. |
| `password authentication failed` | `DB_PASSWORD` does not match the database user. |
| Tables missing | Flyway runs at startup; check the log for `Successfully applied 1 migration`. |
| Port 8080 already in use | Set `SERVER_PORT=8081` (or stop the other process). |
| Tests fail with `assessify_test` errors | Create that database too, or set `TEST_DB_*` variables. |

---

## 15. Environment configuration

All settings are externalized (see [`.env.example`](.env.example)):

| Variable | Purpose | Default |
|---|---|---|
| `APP_PROFILE` / `SPRING_PROFILES_ACTIVE` | selected Spring profile | `dev` |
| `SERVER_PORT` | HTTP port | `8080` |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | datasource | `localhost`, `5432`, `assessify_db`, `assessify_user`, — |
| `DB_POOL_SIZE` | Hikari maximum pool size | `10` |
| `SESSION_COOKIE_SECURE` | `Secure` flag on the session cookie | `false` |
| `PASS_PERCENTAGE` | pass/fail threshold | `40` |
| `EXPIRY_INTERVAL_MS` | expiry sweep interval | `30000` |
| `ASSESSIFY_BOOTSTRAP_TEACHER_EMAIL` / `_PASSWORD` / `_NAME` | production teacher bootstrap | empty (disabled) |
| `THYMELEAF_CACHE`, `LOG_LEVEL` | template caching, log verbosity | `false` (`true` in the Docker image), `INFO` |

---

## 16. First run and account creation

Flyway creates the six tables on first boot. `DataSeeder` then adds a demonstrable data set. The seeder is
idempotent: it looks each account and each examination up before writing, so a restart never duplicates a
row. It runs **only in the `dev` profile**, so a production deployment (`APP_PROFILE=prod`) never creates
accounts with a well-known password; the test suite keeps its own data.

### Demo accounts and seeded examinations

| Role | Name | Email | Password | Author of |
|---|---|---|---|---|
| TEACHER | Dr. Rajesh Kulkarni | `rajesh.kulkarni@assessgate.edu` | `Teacher@123` | BE Computer Engineering: Operating Systems, DBMS & Algorithms |
| TEACHER | Prof. Sneha Deshmukh | `sneha.deshmukh@assessgate.edu` | `Teacher@123` | BE Information Technology: Cloud Computing, Web Security & Networks |
| TEACHER | Dr. Vikram Joshi | `vikram.joshi@assessgate.edu` | `Teacher@123` | BE EXTC Engineering: Signals, Digital Communication & Embedded Systems |
| TEACHER | Prof. Ananya Nair | `ananya.nair@assessgate.edu` | `Teacher@123` | BE AI & Data Science: Machine Learning, Deep Learning & Statistical Inference |
| STUDENT | Demo Student | `student.demo@assessgate.edu` | `Student@123` | — |

Each examination holds **10 verified BE-level questions** (4 options, 1 correct, 1 mark each), is
**PUBLISHED**, and allows 3 attempts. Passwords are BCrypt-hashed by the normal registration path, so the
seed contains no plain-text credential in the database.

1. Open <http://localhost:8080>. The login page has a **Quick demo access** panel: click a pill and the
   email and password fields are filled for you.
2. A teacher sees their own examination and its results; open **Admin** (`/teacher/admin`) for platform
   totals, account provisioning and password reset.
3. The student sees all four published examinations and can attempt any of them.

There is **no separate administrator role**: a teacher *is* the administrator. Any teacher can create
further teachers and students, can reset a password from **Admin → Reset a password**, and can delete an
account from the **All accounts** table. A student's attempts are removed with the account, a teacher who
still owns examinations is refused, and the signed-in account can never delete itself.

The demo seeder runs in the `dev` profile only; the production bootstrap variables
(`ASSESSIFY_BOOTSTRAP_TEACHER_*`) remain available when no account exists yet. To start from an empty
development platform, set `ASSESSIFY_SEED_DEMO_DATA=false`.

---

## 17. Running tests

The suite runs against **real PostgreSQL** (unit, integration, web/RBAC, database constraints). All tests pass; the Testcontainers case runs when a Docker daemon is available and skips itself when it is not:

```bash
# point the tests at a database they may write to
export TEST_DB_HOST=localhost TEST_DB_PORT=5432
export TEST_DB_NAME=assessify_test TEST_DB_USERNAME=assessify_user TEST_DB_PASSWORD=change_this_password

psql -U assessify_user -d assessify_test -c "select 1"   # or: createdb -O assessify_user assessify_test
./mvnw test
```

Every test is wrapped in a transaction that is rolled back, so suites stay independent. Each suite run
re-runs Flyway against the test database.

Coverage by category:

| Suite | Focus | Tests |
|---|---|---|
| `GradingServiceTest` | grading rules, weighting, idempotency, concurrency guard | 7 |
| `QuestionServiceTest` | publish validation, option rules, ordering, deletion safety | 11 |
| `AuthServiceTest` | normalization, hashing, duplicate email, role assignment | 8 |
| `AuthenticationIT` | registration, validation, login, logout, CSRF, role redirect | 20 |
| `RbacIT` | role walls, IDOR, scoping of dashboards and results | 12 |
| `QuizManagementIT` | draft lifecycle, publishing rules, editing, archiving | 19 |
| `AttemptFlowIT` | start, resume, limits, autosave, restore, expiry, submission | 15 |
| `GradingIT` | weighted example, percentages, idempotent submit, sweep | 12 |
| `DatabaseConstraintIT` | unique/partial/check/FK constraints, delete behaviour | 12 |
| `AdminPanelIT` | account provisioning, password reset, platform statistics | 10 |
| `ErrorHandlingIT` | friendly 404 for unknown URLs, 405 for a wrong method | 3 |
| `PostgresContainerIT` | Flyway against a throwaway PostgreSQL container (Docker required) | 1 (skipped without Docker) |
| **Total** | | **130** |

A Testcontainers variant can be enabled when Docker is available
(`@Testcontainers(disabledWithoutDocker = true)`), otherwise the external database above is used.

---

## 18. Production deployment

1. **Provision PostgreSQL** (managed service) and note host, port, database, user, password. Require TLS from
   the provider (add `?sslmode=require` to the JDBC URL via `DB_*` variables or a `SPRING_DATASOURCE_URL`).
2. **Build the image** and push it to your registry:
   ```bash
   docker build -t registry.example.com/assessify:1.0.0 .
   docker push registry.example.com/assessify:1.0.0
   ```
3. **Set the production environment** on the host (Render, Railway, Fly.io, ECS, Kubernetes…):
   ```
   SPRING_PROFILES_ACTIVE=prod
   DB_HOST=…  DB_PORT=5432  DB_NAME=…  DB_USERNAME=…  DB_PASSWORD=…
   SESSION_COOKIE_SECURE=true
   ASSESSIFY_BOOTSTRAP_TEACHER_EMAIL=teacher@your-domain.tld
   ASSESSIFY_BOOTSTRAP_TEACHER_PASSWORD=<strong secret>
   ```
4. **Serve over HTTPS** behind the platform's proxy (or a reverse proxy such as Caddy/Nginx). With
   `SESSION_COOKIE_SECURE=true`, cookies are only sent over HTTPS — required in production.
5. **First boot**: Flyway applies `V1__initial_schema.sql`; `ProductionTeacherProvisioner` creates the teacher
   account if the bootstrap variables are present. Remove the bootstrap password afterwards — the account is
   only created when it does not exist.
6. **Health check**: `GET /login` returns 200; the Dockerfile declares it, and `docker compose` waits for
   PostgreSQL before starting the app.
7. **Scaling**: the app is stateless apart from the HTTP session; use sticky sessions or Spring Session/Redis
   if you run more than one replica. The expiry sweep is safe to run on several replicas (the finalize update
   is guarded by `status = 'IN_PROGRESS'`).

---

## 19. API / route reference

| Method | Route | Access | Purpose |
|---|---|---|---|
| GET | `/` | public | landing page |
| GET/POST | `/login` | public | session login (Spring Security) |
| GET/POST | `/register` | public | student registration |
| GET | `/access-denied` | public | 403 page |
| GET | `/dashboard` | authenticated | redirect by role |
| GET | `/teacher/dashboard` | TEACHER | statistics |
| GET | `/teacher/quizzes` | TEACHER | own examinations |
| GET | `/teacher/published` | TEACHER | published examinations |
| GET/POST | `/teacher/quizzes/new`, `/teacher/quizzes` | TEACHER | create draft |
| GET/POST | `/teacher/quizzes/{id}/edit`, `/teacher/quizzes/{id}` | TEACHER | update draft |
| POST | `/teacher/quizzes/{id}/publish` `…/archive` `…/delete` | TEACHER | lifecycle |
| GET/POST | `/teacher/quizzes/{id}/questions` | TEACHER | question list / add |
| POST | `/teacher/quizzes/{id}/questions/{qid}` | TEACHER | update question |
| POST | `/teacher/quizzes/{id}/questions/{qid}/move` / `…/delete` | TEACHER | reorder / delete |
| GET | `/teacher/quizzes/{id}/preview` | TEACHER | answer-key preview |
| GET | `/teacher/quizzes/{id}/attempts` | TEACHER | paginated attempts |
| GET | `/teacher/attempts/{id}` | TEACHER | one student's graded attempt |
| GET | `/student/dashboard`, `/student/exams` | STUDENT | overview / published exams |
| GET | `/student/exams/{id}/instructions` | STUDENT | rules page |
| POST | `/student/exams/{id}/start` | STUDENT | start or resume an attempt |
| GET | `/student/attempts/{id}` | STUDENT (owner) | timed exam interface |
| POST | `/student/attempts/{id}/answers` | STUDENT (owner) | autosave (JSON) |
| POST | `/student/attempts/{id}/submit` | STUDENT (owner) | submit & grade |
| GET | `/student/attempts/{id}/result`, `…/review` | STUDENT (owner) | result / answer review |
| GET/POST | `/student/profile`, `/student/profile/password` | STUDENT | profile & password |
| POST | `/logout` | authenticated | ends the session |

---

## 20. Future improvements

- Question banks and reusable pools, plus tagging across examinations.
- Question types beyond single-choice (multi-select, numeric, short answer with rubrics).
- Partial credit policies and per-question negative marking.
- Institution/organisation tenancy with per-department isolation.
- Rich analytics (difficulty index, discrimination index, per-topic performance).
- Email notifications and a password reset flow.
- Optional multi-factor authentication for teachers.
- Redis-backed sessions for horizontal scaling and a distributed expiry scheduler.

---

## 21. Verification notes

- `./mvnw verify` compiles, runs the suite against PostgreSQL (130 passing, including the Testcontainers case
  when Docker is running) and packages `target/assessify.jar`.
- The full teacher → student workflow (create → publish → attempt → timed answering → auto-graded result) is
  covered by the integration suites and was exercised manually in the browser.
- `docker compose up -d --build` was executed successfully: the image builds from this Dockerfile, the
  PostgreSQL 16 container reports healthy, the app container becomes healthy on port 8080, Flyway migrates
  the empty database, and Flyway migrated the schema with no seeded rows.
  The compose stack publishes PostgreSQL on host port **5434** by default in that local run to avoid the
  developer's own server on 5432.

### Bugs found and fixed while building this

1. **Question re-ordering violated a table check.** Moving a question up wrote negative `position` values,
   which the `ck_questions_position (position > 0)` constraint rejected with a 500. The fix shifts the
   affected positions by `+1000` inside the same transaction (the window never collides with the final
   1..n values), so the ordering is rewritten without weakening the constraint.
2. **The draft question form silently disappeared.** Templates compared the `QuizStatus` enum with a string
   literal (`th:if="${quiz.status == 'DRAFT'}"`), which is always false for an enum, so editable drafts
   rendered as if they were published. Comparing `quiz.status.name()` fixed the page and the publish banner.
3. **Grading an unanswered question aborted the whole submission.** The insert stored `is_correct = false`
   with a `NULL` option reference, which `ck_attempt_answers_correct` rejected. The constraint now reads
   `is_correct IS NOT TRUE OR selected_option_id IS NOT NULL`: a graded answer must point at an option, while
   an unanswered one is still recorded with zero marks.
