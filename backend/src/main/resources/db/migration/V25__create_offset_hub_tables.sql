-- V25: Carbon Offsets Hub persistence tables (estimated/simulated Eco-Points pledges).
-- Note: Demo project rows are explicitly marked ESTIMATED_DEMO and do NOT
-- represent real-world verified carbon credits, registries, or purchases.

CREATE TABLE IF NOT EXISTS offset_projects (
    id                           BIGINT AUTO_INCREMENT PRIMARY KEY,
    code                         VARCHAR(50)    UNIQUE NOT NULL,
    title                        VARCHAR(160)   NOT NULL,
    location                     VARCHAR(160)   NOT NULL,
    category                     VARCHAR(80)    NOT NULL,
    unit_name                    VARCHAR(40)    NOT NULL,
    estimated_kg_co2e_per_unit   DECIMAL(10, 2) NOT NULL,
    points_per_unit              INT            NOT NULL,
    reference_price_inr_per_unit DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    verification_status          VARCHAR(30)    NOT NULL DEFAULT 'ESTIMATED_DEMO',
    description                  VARCHAR(500),
    icon_key                     VARCHAR(40),
    active                       BOOLEAN        NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS offset_commitments (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id             BIGINT         NOT NULL,
    organisation_id     BIGINT         NULL,
    project_id          BIGINT         NOT NULL,
    units               INT            NOT NULL,
    estimated_offset_kg DECIMAL(10, 2) NOT NULL,
    points_cost         INT            NOT NULL,
    reference_id        VARCHAR(40)    UNIQUE NOT NULL,
    idempotency_key     VARCHAR(80)    UNIQUE NOT NULL,
    status              VARCHAR(30)    NOT NULL DEFAULT 'SIMULATED_PLEDGE',
    pledge_date         DATE           NOT NULL,
    created_at          TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_offset_commit_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_offset_commit_project FOREIGN KEY (project_id) REFERENCES offset_projects (id)
);

CREATE INDEX idx_offset_commit_user ON offset_commitments (user_id);
CREATE INDEX idx_offset_commit_org ON offset_commitments (organisation_id);

CREATE TABLE IF NOT EXISTS offset_bonus_claims (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id        BIGINT NOT NULL,
    claim_date     DATE   NOT NULL,
    points_awarded INT    NOT NULL,
    CONSTRAINT uq_offset_bonus_user_date UNIQUE (user_id, claim_date),
    CONSTRAINT fk_offset_bonus_user FOREIGN KEY (user_id) REFERENCES users (id)
);
