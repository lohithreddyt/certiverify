-- Runs once, the first time the PostgreSQL container starts.
-- Each microservice owns its own database.
CREATE DATABASE certiverify_auth;
CREATE DATABASE certiverify_application;
CREATE DATABASE certiverify_certificate;
