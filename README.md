# Troncal Pathfinder

## Run locally

From the repository root, start PostgreSQL and the API with Docker Compose:

```powershell
docker compose up --build
```

Flyway creates the schema. On an empty database, the API imports the checked-in
files from `data/` automatically; it does not download source data at startup.
The API health endpoint is available at <http://localhost:8080/actuator/health>.

To explicitly re-import the dataset and exit:

```powershell
docker compose run --rm api import
```

Set `IMPORT_ON_START=false` to disable automatic imports on normal startup.
