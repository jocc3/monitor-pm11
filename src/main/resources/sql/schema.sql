CREATE TABLE IF NOT EXISTS access__user (
    username VARCHAR(64) PRIMARY KEY,
    password VARCHAR(100) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE TABLE IF NOT EXISTS access__role (
    username VARCHAR(64) NOT NULL REFERENCES access__user(username),
    authority VARCHAR(32) NOT NULL CHECK (authority IN ('ROLE_ADMIN', 'ROLE_READER')),
    PRIMARY KEY (username, authority)
);
CREATE TABLE IF NOT EXISTS application__config (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    health_url VARCHAR(2048) NOT NULL UNIQUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS monitor__check (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    application_id BIGINT NOT NULL REFERENCES application__config(id),
    checked_at TIMESTAMP WITH TIME ZONE NOT NULL,
    status VARCHAR(4) NOT NULL CHECK (status IN ('UP', 'DOWN')),
    reason VARCHAR(40) NOT NULL,
    http_status INTEGER,
    duration_ms BIGINT NOT NULL CHECK (duration_ms >= 0)
);
CREATE INDEX IF NOT EXISTS monitor__check_application_time ON monitor__check(application_id, checked_at, id);
