CREATE TABLE dataset_version (
  id BIGSERIAL PRIMARY KEY,
  source_name TEXT NOT NULL,
  source_url TEXT NOT NULL,
  license TEXT NOT NULL,
  fetched_on DATE NOT NULL,
  content_sha256 TEXT NOT NULL UNIQUE,
  station_count INT NOT NULL,
  connection_count INT NOT NULL,
  imported_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE trunk (
  letter CHAR(1) PRIMARY KEY,
  name TEXT NOT NULL,
  color TEXT NOT NULL
);

CREATE TABLE station (
  id INT PRIMARY KEY,
  name TEXT NOT NULL,
  name_norm TEXT NOT NULL,
  lat DOUBLE PRECISION NOT NULL,
  lon DOUBLE PRECISION NOT NULL,
  trunk_letter CHAR(1) NOT NULL REFERENCES trunk(letter),
  trazado_id TEXT NOT NULL,
  operating_stage SMALLINT NOT NULL CHECK (operating_stage BETWEEN 1 AND 4)
);

CREATE INDEX station_name_norm_idx ON station (name_norm text_pattern_ops);

CREATE TABLE connection (
  from_station INT NOT NULL REFERENCES station(id),
  to_station INT NOT NULL REFERENCES station(id),
  kind TEXT NOT NULL CHECK (kind IN ('RIDE', 'TRANSFER')),
  trunk_letter CHAR(1) REFERENCES trunk(letter),
  distance_m INT NOT NULL CHECK (distance_m > 0),
  PRIMARY KEY (from_station, to_station),
  CHECK (from_station < to_station)
);

CREATE TABLE app_user (
  id BIGSERIAL PRIMARY KEY,
  email TEXT NOT NULL,
  password_hash TEXT NOT NULL,
  lang CHAR(2) NOT NULL DEFAULT 'es' CHECK (lang IN ('es', 'en')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX app_user_email_uq ON app_user (lower(email));

CREATE TABLE favorite_route (
  id BIGSERIAL PRIMARY KEY,
  user_id BIGINT NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
  origin_id INT NOT NULL REFERENCES station(id),
  destination_id INT NOT NULL REFERENCES station(id),
  algorithm TEXT NOT NULL CHECK (algorithm IN ('BFS', 'DIJKSTRA', 'ASTAR')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (user_id, origin_id, destination_id, algorithm)
);
