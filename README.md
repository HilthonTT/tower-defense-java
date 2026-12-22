# tower-defense

A tower defense game in Java 21: hold the road for 20 waves on five maps. Play offline, or sign in to earn coins,
unlock towers and join the rankings. The backend plays every recorded game again with the same rules, so a score
cannot be made up.

![The last wave on Borderland](docs/media/last-wave.gif)

| | |
|---|---|
| ![Choosing a map](docs/media/menu.png) | ![Building a tower](docs/media/placing-a-tower.png) |
| ![Rockets on Quarry Crossing](docs/media/rockets.gif) | ![A juggernaut knocks out a tower](docs/media/juggernaut.gif) |

The project is split into Gradle modules:

- `rules`: the game rules, shared by the backend and the client.
- `backend`: the game backend: PostgreSQL, a plain JDK HTTP server and Jackson.
- `client`: the JavaFX game.

## Requirements

- Any JDK 17 or newer to start Gradle. The build itself uses JDK 21, which Gradle downloads if it is not installed.
- Docker, to run the database or the whole stack.

## Play

```sh
./gradlew :client:run
```

Choose "Play without an account" to play right away. To use an account, start the backend first; see
[Run with Docker](#run-with-docker).

| Key               | What it does                                        |
|-------------------|-----------------------------------------------------|
| `1` to `4`        | Pick up a tower; click a free tile to build it      |
| Shift and click   | Build, and keep the tower in hand for the next tile |
| Space             | Start the next wave                                 |
| `U`               | Upgrade the selected tower                          |
| `S`               | Sell the selected tower                             |
| `C`               | Clear the selected tree or rock                     |
| `P`               | Pause                                               |
| `F`               | Change the speed: 1, 2 or 3 times                   |
| Esc, right click  | Put the tower down, or deselect                     |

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

The shop starts empty, so the twin cannon and the rocket launcher stay locked until you give them a price. Use the
`ADMIN_API_KEY` from `.env`:

```sh
curl -X PUT http://localhost:8080/v1/admin/shop/ROCKET -H "X-Api-Key: $ADMIN_API_KEY" \
  -H "Content-Type: application/json" -d '{"currency": "coins", "price": 400, "active": true}'
```

The other tower is `TWIN`.

Optional extras:

- `docker compose --profile monitoring up -d`: dashboards at http://localhost:3001
- `docker compose --profile rabbitmq up -d`: RabbitMQ (set `RABBITMQ_PASSWORD` in `.env`)

## Credits

The pictures are from [Kenney](https://kenney.nl): the Tower Defense (top-down) pack and the UI pack RPG extension,
both CC0. The fonts are [Lilita One](https://fonts.google.com/specimen/Lilita+One) and
[Nunito](https://fonts.google.com/specimen/Nunito), both under the SIL Open Font License. The code is under the [MIT License](LICENSE).
