CREATE TABLE subscription_plan (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    description TEXT,
    duration_days INTEGER NOT NULL,
    price DECIMAL(12,2) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_subscription_plan_duration CHECK (duration_days > 0),
    CONSTRAINT chk_subscription_plan_price CHECK (price >= 0)
);

CREATE INDEX idx_subscription_plan_active ON subscription_plan (active);

CREATE TABLE user_subscription (
    id BIGSERIAL PRIMARY KEY,
    user_id UUID NOT NULL,
    plan_id BIGINT NOT NULL REFERENCES subscription_plan (id),
    plan_name VARCHAR(100) NOT NULL,
    plan_price DECIMAL(12,2) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_user_subscription_status CHECK (status IN ('ACTIVE', 'EXPIRED', 'CANCELLED')),
    CONSTRAINT chk_user_subscription_dates CHECK (end_date >= start_date)
);

CREATE INDEX idx_user_subscription_user_id ON user_subscription (user_id);
CREATE INDEX idx_user_subscription_status ON user_subscription (status);
CREATE INDEX idx_user_subscription_end_date ON user_subscription (end_date);
CREATE UNIQUE INDEX idx_user_subscription_one_active ON user_subscription (user_id) WHERE status = 'ACTIVE';
