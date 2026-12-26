CREATE TABLE pageant_edition (
    id BIGSERIAL PRIMARY KEY,
    year INTEGER NOT NULL UNIQUE,
    title VARCHAR(200) NOT NULL,
    registration_open BOOLEAN NOT NULL DEFAULT FALSE,
    registration_deadline DATE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_pageant_edition_year CHECK (year BETWEEN 2020 AND 2100)
);

CREATE INDEX idx_pageant_edition_registration_open ON pageant_edition (registration_open);

CREATE TABLE contestant_registration (
    id BIGSERIAL PRIMARY KEY,
    edition_id BIGINT NOT NULL REFERENCES pageant_edition (id),
    user_id UUID,
    full_name VARCHAR(200) NOT NULL,
    email VARCHAR(200),
    phone VARCHAR(20) NOT NULL,
    birth_date DATE NOT NULL,
    city VARCHAR(100) NOT NULL,
    motivation TEXT,
    photo_url VARCHAR(500),
    status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED',
    rejection_reason TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_contestant_registration_status CHECK (
        status IN ('SUBMITTED', 'REVIEWING', 'APPROVED', 'REJECTED')
    ),
    CONSTRAINT chk_contestant_registration_contact CHECK (email IS NOT NULL OR phone IS NOT NULL),
    CONSTRAINT chk_contestant_registration_rejected_reason CHECK (
        status <> 'REJECTED' OR rejection_reason IS NOT NULL
    )
);

CREATE INDEX idx_contestant_registration_edition_id ON contestant_registration (edition_id);
CREATE INDEX idx_contestant_registration_status ON contestant_registration (status);
CREATE INDEX idx_contestant_registration_user_id ON contestant_registration (user_id);
CREATE INDEX idx_contestant_registration_phone ON contestant_registration (phone);
CREATE INDEX idx_contestant_registration_email ON contestant_registration (email);

CREATE UNIQUE INDEX idx_contestant_registration_unique_phone_per_edition
    ON contestant_registration (edition_id, phone);
CREATE UNIQUE INDEX idx_contestant_registration_unique_email_per_edition
    ON contestant_registration (edition_id, email) WHERE email IS NOT NULL;
