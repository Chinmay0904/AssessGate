# AssessGate

AssessGate is a Java web application where teachers publish timed multiple-choice exams and students receive automatically graded results.

## 1. Problem Statement

Manual grading takes time, especially when students get several attempts. AssessGate tracks each deadline, keeps submissions separate and applies the same marking rules to everyone.

## 2. What the Project Does

- **Teachers** create exams, edit and reorder questions, publish or archive exams, inspect their students’ attempts and manage accounts.
- **Students** register, browse published exams, resume unfinished work and review their own scores and answers.

The public pages use the full screen width. Sign-in and registration forms stay centered, and navigation wraps on smaller screens.

![AssessGate landing page with four assessment features](docs/screenshots/landing-page.png)

| Sign in | Student registration |
|---|---|
| ![Empty sign-in form](docs/screenshots/login-page.png) | ![Student registration form](docs/screenshots/student-registration.png) |

[View all application screenshots](docs/screenshots/)

## 3. How It Works

**Teacher** · Sign in → Create exam → Add questions → Publish → View results

**Student** · Register or sign in → Select exam → Answer questions → Submit → View result

Teachers preview the answer key before publication. Published questions are locked.

## 4. Technology Stack

| Technology | Why it is used |
|---|---|
| Java 21 | Implements the exam rules and scoring |
| Spring Boot 3.5.16 and Spring MVC | Start the web server and route requests |
| Spring Security 6 | Handles sessions, login, permissions and CSRF protection |
| Thymeleaf, HTML and CSS | Render the pages and adapt them to different screens |
| Vanilla JavaScript | Updates the timer, saves answers and manages navigation |
| JdbcTemplate | Runs parameterized SQL from Java |
| PostgreSQL 16 | Stores accounts, exams and results |
| Flyway | Applies numbered database changes in order |
| Maven Wrapper | Builds the application and runs tests |
| Docker Compose | Starts the application and database together |

## 5. Architecture

```text
Browser → Spring Security → Controller → Service → Repository → PostgreSQL
Browser ← HTML rendered by Thymeleaf ← Controller
```

Spring Security checks access first. A controller receives a request and calls a service. The service applies the business rules, including ownership checks. A repository reads or writes database rows. Thymeleaf turns the returned data into HTML. Autosave uses a small JSON response so the page stays open.

## 6. Important Project Logic

- **Login.** Spring Security checks the password against a BCrypt hash and starts a session. Public registration always creates a student. Teachers can create other teachers.
- **Publication.** A draft needs at least one question and 10 total marks. Each question needs four options and exactly one correct answer.
- **Attempts.** Starting an exam locks its database row while the server checks the limit. A repeated start returns the existing active attempt.
- **Timing.** The stored deadline survives refreshes. A background task grades expired attempts even when the browser closes.
- **Autosave.** Each choice goes to the server with an answer revision. An older write cannot replace a newer answer. Failed saves can be retried.
- **Grading.** A correct selection earns the question’s full marks. Wrong and blank answers earn zero. For questions worth 4, 3 and 3 marks, getting the first two right gives 7/10, or 70%. The default pass mark is 40%.
- **Submission.** The server locks the attempt and saves the grade in one transaction. Repeating the request returns the stored result.

## 7. Database

| Table | What it stores |
|---|---|
| `users` | Names, email addresses, password hashes and roles |
| `quizzes` | Owner, title, duration, attempt limit and publication status |
| `questions` | Question text, order and marks |
| `answer_options` | Choices and the answer key |
| `exam_attempts` | Student, exam, deadline, status and score |
| `attempt_answers` | Selected option, revision and marks awarded per question |

## 8. How to Run Locally

Install Git and start Docker Desktop with Linux containers. Run these PowerShell commands once. Keep the generated development file private.

```powershell
git clone https://github.com/Chinmay0904/AssessGate.git
cd AssessGate
if (!(Test-Path .env.dev)) {
    (Get-Content .env.example).Replace('change_this_password', [guid]::NewGuid().ToString('N')).Replace('APP_PROFILE=prod','APP_PROFILE=dev').Replace('DB_HOST_PORT=5432','DB_HOST_PORT=55440').Replace('SERVER_PORT=8080','SERVER_PORT=18081') | Set-Content .env.dev
}
docker compose -p assessgate-local --env-file .env.dev up --build --wait -d
```

Open [AssessGate](http://127.0.0.1:18081). Stop both services without deleting the database with this command.

```powershell
docker compose -p assessgate-local --env-file .env.dev down
```

**Alternative Maven startup.** Install JDK 21 and set `JAVA_HOME`. With the full stack stopped, run just PostgreSQL in Docker. Press Ctrl+C to stop Java, then use the same Compose stop command.

```powershell
docker compose -p assessgate-local --env-file .env.dev up --wait -d postgres
$env:DB_USERNAME='assessify_user'
$env:DB_PASSWORD=((Get-Content .env.dev | Select-String '^DB_PASSWORD=').Line -split '=',2)[1]
$env:DB_HOST='127.0.0.1'
$env:DB_PORT='55440'
$env:SERVER_PORT='18081'
$env:SERVER_ADDRESS='127.0.0.1'
$env:SPRING_PROFILES_ACTIVE='dev'
.\mvnw.cmd spring-boot:run
```

## 9. Demo Login

**Local development only.** The `dev` profile seeds these accounts. Keep development and production databases separate. Switching profiles does not remove existing accounts.

| Role | Email | Password |
|---|---|---|
| Teacher | rajesh.kulkarni@assessgate.edu | Teacher@123 |
| Student | student.demo@assessgate.edu | Student@123 |

## 10. How to Test

In a fresh PowerShell window, use JDK 21 and Docker Desktop. Wait for `accepting connections` before running Maven.

```powershell
docker run --rm -d --name assessgate-test -p 127.0.0.1:55441:5432 -e POSTGRES_DB=assessify_test -e POSTGRES_USER=assessify_user -e POSTGRES_PASSWORD=secret postgres:16-alpine
docker exec assessgate-test pg_isready -h 127.0.0.1 -U assessify_user -d assessify_test
$env:TEST_DB_PORT='55441'
.\mvnw.cmd clean verify
docker stop assessgate-test
```

JUnit, Mockito and MockMvc check login, access rules, publication, answer saving, expiry and grading. Testcontainers also checks migrations on a fresh PostgreSQL instance.

## 11. How to Explain This Project in an Interview

“I built AssessGate to reduce the work of marking exams and tracking repeat attempts. It uses Java, Spring Boot and PostgreSQL, with Thymeleaf for the pages. Teachers create questions, assign marks and publish an exam. When a student starts, the server records a deadline and the browser saves each answer as they work. On submission, Java compares the saved choices with the answer key and adds up the marks. I kept the deadline and grading on the server so changing the browser clock cannot extend the exam. A database lock also prevents two submissions from grading the same attempt twice.”

## 12. Quick Revision

- [ ] Purpose — timed exams and automatic marking
- [ ] Backend — Java and Spring Boot
- [ ] Frontend — Thymeleaf, CSS and JavaScript
- [ ] Database — PostgreSQL with Flyway
- [ ] Authentication — Spring Security, BCrypt and sessions
- [ ] Architecture — controller → service → repository
- [ ] Workflow — publish → attempt → submit → review
- [ ] Grading — earned marks ÷ total marks × 100
- [ ] Timer — stored deadline and expiry sweep
- [ ] Startup — `docker compose -p assessgate-local --env-file .env.dev up --build --wait -d`
