CREATE INDEX idx_jobs_created_at_id
    ON jobs (created_at DESC, id DESC);