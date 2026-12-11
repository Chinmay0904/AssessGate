# AssessGate

A Java web application for online engineering exams, with automatic grading on the server.

![Java 21](https://img.shields.io/badge/Java-21-1E3A8A)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5-2563EB)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16%2B-336791)
![Thymeleaf](https://img.shields.io/badge/Thymeleaf-3-005F0F)
![Spring Security](https://img.shields.io/badge/Spring%20Security-6-6DB33F)
[![GitHub](https://img.shields.io/badge/GitHub-Chinmay0904%2FAssessGate-181717?logo=github)](https://github.com/Chinmay0904/AssessGate)

## What is AssessGate?

AssessGate is a Java-based web application for conducting online engineering exams.
Teachers create timed multiple-choice quizzes, and students take them in the browser.
The Java backend keeps the exam clock, checks every answer and saves the score in PostgreSQL.
Scores never come from the browser, so a student cannot change a result with developer tools.

## Tech stack

| Layer | Technology |
|---|---|
| Language | **Java 21** |
| Backend | Spring Boot 3.5, Spring MVC |
| Security | Spring Security 6 (form login, sessions, CSRF, BCrypt) |
| Database access | Spring JDBC (`JdbcTemplate`), plain SQL |
| Database | PostgreSQL 16+ |
| Views | Thymeleaf, HTML, CSS, JavaScript |
| Build | Maven (wrapper included) |
| Tests | JUnit 5, Mockito, Spring Boot Test, MockMvc |

## Key features

**Teacher capabilities**

- Create an exam with a title, duration and number of attempts.
- Add questions with four options and one correct answer.
- Publish only when the exam passes server-side checks.
- See every attempt, with marks, percentage and pass/fail.
- Manage accounts: create teachers or students, reset a password, delete an account.
- Filter and search the account list.

**Student capabilities**

- Register, sign in and see only published exams.
- Start a timed attempt with a server-controlled countdown.
- Answers save automatically while the exam runs.
- Submit and get the score at once, with a per-question review.
- See past results on the dashboard.

## Screenshots

| Landing page | Sign in |
|---|---|
| ![Landing page](docs/screenshots/landing-page.png) | ![Sign in page](docs/screenshots/login-page.png) |

| Teacher examinations | Published examinations |
|---|---|
| ![Teacher examination list](docs/screenshots/teacher-exams.png) | ![Published examination list](docs/screenshots/published-exams.png) |

![Administration panel with student performance and accounts](docs/screenshots/admin-panel.png)

## Demo login accounts

Demo data loads in the `dev` profile (the default). All demo passwords are hashed with BCrypt.

| Role | Name | Email | Password |
|---|---|---|---|
| Teacher | Dr. Rajesh Kulkarni (Computer) | `rajesh.kulkarni@assessgate.edu` | `Teacher@123` |
| Teacher | Prof. Sneha Deshmukh (IT) | `sneha.deshmukh@assessgate.edu` | `Teacher@123` |
| Teacher | Dr. Vikram Joshi (EXTC) | `vikram.joshi@assessgate.edu` | `Teacher@123` |
| Teacher | Prof. Ananya Nair (AI & DS) | `ananya.nair@assessgate.edu` | `Teacher@123` |
| Student | Demo Student | `student.demo@assessgate.edu` | `Student@123` |

The login page has a **Quick demo access** panel. Click a pill to fill the form.

The source code is at <https://github.com/Chinmay0904/AssessGate>.

## How to run locally

1. **Install Java 21 and PostgreSQL 16 or newer.**
2. **Create the database.** Run these commands, then set the password if you change it:
   ```bash
   psql -U postgres -c "CREATE DATABASE assessify_db;"
   export DB_USERNAME=postgres DB_PASSWORD=postgres
   ```
3. **Start the application.** Flyway creates the tables and the demo data loads on first run.
   ```bash
   ./mvnw spring-boot:run     # Windows: mvnw.cmd spring-boot:run
   ```
4. **Open** <http://localhost:8080> and sign in with a demo account above.
