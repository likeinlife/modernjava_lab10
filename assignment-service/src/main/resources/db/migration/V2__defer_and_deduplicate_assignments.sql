-- У существующих dev-баз Hibernate мог создать CHECK со старым набором значений.
ALTER TABLE assignments DROP CONSTRAINT IF EXISTS assignments_status_check;
ALTER TABLE assignment_status_history DROP CONSTRAINT IF EXISTS assignment_status_history_status_check;

ALTER TABLE assignments ALTER COLUMN task_title DROP NOT NULL;
ALTER TABLE assignments ALTER COLUMN task_priority DROP NOT NULL;
ALTER TABLE assignments ALTER COLUMN status TYPE VARCHAR(32);
ALTER TABLE assignment_status_history ALTER COLUMN status TYPE VARCHAR(32);

ALTER TABLE assignments ADD CONSTRAINT assignments_status_check
    CHECK (status IN ('ASSIGNED', 'CONFIRMED', 'CANCELLED', 'PENDING_TASK_CHECK', 'REJECTED'));
ALTER TABLE assignment_status_history ADD CONSTRAINT assignment_status_history_status_check
    CHECK (status IN ('ASSIGNED', 'CONFIRMED', 'CANCELLED', 'PENDING_TASK_CHECK', 'REJECTED'));

CREATE TABLE processed_assignment_requests (
    idempotency_key VARCHAR(255) PRIMARY KEY,
    assignment_id BIGINT NOT NULL UNIQUE REFERENCES assignments(id)
);
