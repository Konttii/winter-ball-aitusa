CREATE TABLE banned_students (
    id BIGSERIAL PRIMARY KEY,
    email VARCHAR(64) UNIQUE,
    telegram_id BIGINT UNIQUE,
    reason VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_banned_identifier CHECK (email IS NOT NULL OR telegram_id IS NOT NULL)
);

CREATE TABLE email_verifications (
    id BIGSERIAL PRIMARY KEY,
    telegram_id BIGINT NOT NULL,
    email VARCHAR(64) NOT NULL,
    code_hash VARCHAR(64) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    expires_at TIMESTAMPTZ NOT NULL,
    verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_email_verifications_tg_email ON email_verifications (telegram_id, email, created_at DESC);
CREATE INDEX idx_email_verifications_expires ON email_verifications (expires_at);

CREATE TABLE registrations (
    id BIGSERIAL PRIMARY KEY,
    telegram_id BIGINT NOT NULL UNIQUE,
    telegram_username VARCHAR(64),
    email VARCHAR(64) NOT NULL UNIQUE,
    full_name VARCHAR(120) NOT NULL,
    student_group VARCHAR(32) NOT NULL,
    qr_token VARCHAR(64) NOT NULL UNIQUE,
    checked_in BOOLEAN NOT NULL DEFAULT FALSE,
    checked_in_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_registrations_qr_token ON registrations (qr_token);
