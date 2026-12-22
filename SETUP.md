# Setup from scratch

Use your personal computer, not a work laptop. Docker is the easiest path: you do NOT need Java or Maven installed.

## What Docker is
An image is a packaged copy of the app and everything it needs. A container is that image running.
`Dockerfile` says how to build the image. `docker-compose.yml` starts the app and a PostgreSQL database together.

## 1. Install Docker Desktop
- Windows: open PowerShell as administrator, run `wsl --install`, restart. Then download Docker Desktop from https://www.docker.com/products/docker-desktop/ and install it with the WSL 2 option.
- Mac: download the version for your chip (Apple or Intel) from the same page.

Open Docker Desktop and wait until it says the engine is running. Check in a terminal:

    docker --version
    docker compose version

## 2. Run the app
Unzip `paytrace.zip`. Open a terminal inside the `paytrace` folder (the one containing `docker-compose.yml`).

    docker compose up --build

The first build downloads a lot and can take several minutes. It also runs the test.
Open http://localhost:3000

- Stop: press Ctrl+C, then `docker compose down` (data is kept)
- Erase the data too: `docker compose down -v`
- After editing code: `docker compose up --build`

## 3. Put the code on GitHub
1. Create an account at https://github.com and a new public repository named `paytrace`.
2. Choose "uploading an existing file".
3. Drag in everything INSIDE the `paytrace` folder, then commit. `Dockerfile` must be at the top level.

## 4. Host a demo on Render (not yet verified)
1. New, Web Service, pick the repository, language Docker, instance type Free.
2. Add environment variables:
   - DEMO_PASSWORD: a long private password (admin, manager, analyst)
   - VIEWER_PASSWORD: a different password you can share
   - SPRING_KAFKA_LISTENER_AUTO_STARTUP=false
   - SPRING_KAFKA_ADMIN_AUTO_CREATE=false
3. Open the onrender.com link and sign in as `viewer`.

This demo uses the in-memory database and has no Kafka, so confirmation events do not work online.

## If something fails
- "Cannot connect to the Docker daemon": open Docker Desktop and wait.
- "Port is already allocated": in `docker-compose.yml` change "8080:8080" to "8081:8080" and open port 8081.
- Build error: copy the last 30 lines and ask for help.
