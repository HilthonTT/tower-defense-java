# tower-defense

Java 21 tower defense game, split into Gradle modules:

- `rules`: the game rules, shared by the backend and the client.
- `backend`: the game backend: PostgreSQL, a plain JDK HTTP server and Jackson.
- `client`: the JavaFX game.

## Requirements

- Any JDK 17 or newer to start Gradle. The build itself uses JDK 21, which Gradle downloads if it is not installed.
- Docker, to run the database or the whole stack.

## Build and test

```sh
./gradlew build
```

`AppTest` (the whole backend) and `EventBusTest` are skipped unless they get a PostgreSQL database of their own:

```sh
docker run -d --name game-test -p 127.0.0.1:5433:5432 -e POSTGRES_USER=game -e POSTGRES_PASSWORD=game postgres:17-alpine
TEST_DATABASE_URL=jdbc:postgresql://localhost:5433/game ./gradlew build
```

## Run locally

```sh
./gradlew :backend:run
```

The server needs these environment variables, and says which one is missing or wrong:

| Variable            | Example                                                        |
|---------------------|----------------------------------------------------------------|
| `DATABASE_URL`      | `jdbc:postgresql://localhost:5432/game`                        |
| `DATABASE_USER`     | `game`                                                         |
| `DATABASE_PASSWORD` |                                                                |
| `ADMIN_API_KEY`     | At least 32 characters; create one with `openssl rand -hex 32` |

It creates and updates its tables when it starts. It listens on port 8080; set `PORT` to change it.

| Endpoint      | Meaning                                         |
|---------------|-------------------------------------------------|
| `GET /health` | The process is up.                              |
| `GET /ready`  | The server can reach its database (503 if not). |

Errors come back as problem details (RFC 9457), where `title` is a fixed code that programs can check:
`{"title": "not_found", "status": 404, "detail": "...", "requestId": "..."}`. Wrong fields are listed in `errors`.

## Run with Docker

```sh
cp .env.example .env   # then fill in the values
docker compose up -d --build
```

Optional extras:

- `docker compose --profile monitoring up -d`: dashboards at http://localhost:3001
- `docker compose --profile rabbitmq up -d`: RabbitMQ (set `RABBITMQ_PASSWORD` in `.env`)
