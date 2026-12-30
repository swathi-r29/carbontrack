-- V23: Fix challenges.organisation_id schema drift and add missing performance/integrity indexes

ALTER TABLE challenges ADD COLUMN organisation_id BIGINT NULL;

CREATE INDEX idx_challenges_org_id ON challenges (organisation_id);
CREATE INDEX idx_alerts_user_type_created ON alerts (user_id, alert_type, created_at);
CREATE INDEX idx_goals_user_id ON goals (user_id);
CREATE INDEX idx_user_badges_user_id ON user_badges (user_id);
CREATE INDEX idx_activity_logs_log_date ON activity_logs (log_date);
