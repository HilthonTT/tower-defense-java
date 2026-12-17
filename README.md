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

## Run locally

```sh
./gradlew :backend:run
```

Without `DATABASE_URL` the server starts without a database. It listens on port 8080; set `PORT` to change it.

| Endpoint      | Meaning                                         |
|---------------|-------------------------------------------------|
| `GET /health` | The process is up.                              |
| `GET /ready`  | The server can reach its database (503 if not). |

Errors always come back as JSON: `{"code": "...", "message": "...", "details": []}`.

## Run with Docker

```sh
cp .env.example .env   # then fill in the values
docker compose up -d --build
```

Optional extras:

- `docker compose --profile monitoring up -d`: dashboards at http://localhost:3001
- `docker compose --profile rabbitmq up -d`: RabbitMQ (set `RABBITMQ_PASSWORD` in `.env`)
