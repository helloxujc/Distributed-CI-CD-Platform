-- CI/CD System Database Initialization Script
-- This script creates the database schema for the Report Service

-- Create database (if not exists)
-- Note: This is handled by POSTGRES_DB environment variable in docker-compose

-- Create schema version table for migrations
CREATE TABLE IF NOT EXISTS schema_version (
                                              version INTEGER PRIMARY KEY,
                                              description VARCHAR(255),
    applied_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
    );

-- Insert initial version
INSERT INTO schema_version (version, description)
VALUES (1, 'Initial schema creation')
    ON CONFLICT (version) DO NOTHING;

-- Pipeline definition
CREATE TABLE IF NOT EXISTS pipelines (
                                         name VARCHAR(255) PRIMARY KEY,
    description TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
    );

-- Pipeline execution runs
CREATE TABLE IF NOT EXISTS pipeline_runs (
                                             id SERIAL PRIMARY KEY,
                                             pipeline_name VARCHAR(255) NOT NULL REFERENCES pipelines(name) ON DELETE CASCADE,
    run_no INTEGER NOT NULL,
    status VARCHAR(50) NOT NULL,
    git_repo VARCHAR(512) NOT NULL,
    git_branch VARCHAR(255) NOT NULL,
    git_hash VARCHAR(64) NOT NULL,
    start_time TIMESTAMP NOT NULL,
    end_time TIMESTAMP,
    UNIQUE(pipeline_name, run_no),
    CONSTRAINT valid_status CHECK (status IN ('INITIALIZING', 'RUNNING', 'SUCCESS', 'FAILED', 'CANCELLED'))
    );

-- Stage execution within a pipeline run
CREATE TABLE IF NOT EXISTS stage_runs (
                                          id SERIAL PRIMARY KEY,
                                          pipeline_run_id INTEGER NOT NULL REFERENCES pipeline_runs(id) ON DELETE CASCADE,
    name VARCHAR(255) NOT NULL,
    stage_order INTEGER NOT NULL,
    status VARCHAR(50) NOT NULL,
    start_time TIMESTAMP NOT NULL,
    end_time TIMESTAMP,
    CONSTRAINT valid_stage_status CHECK (status IN ('PENDING', 'RUNNING', 'SUCCESS', 'FAILED', 'SKIPPED'))
    );

-- Job execution within a stage
CREATE TABLE IF NOT EXISTS job_runs (
                                        id SERIAL PRIMARY KEY,
                                        stage_run_id INTEGER NOT NULL REFERENCES stage_runs(id) ON DELETE CASCADE,
    name VARCHAR(255) NOT NULL,
    image VARCHAR(512) NOT NULL,
    script TEXT NOT NULL,
    status VARCHAR(50) NOT NULL,
    logs TEXT,
    start_time TIMESTAMP NOT NULL,
    end_time TIMESTAMP,
    CONSTRAINT valid_job_status CHECK (status IN ('PENDING', 'RUNNING', 'SUCCESS', 'FAILED', 'SKIPPED'))
    );

-- Create indexes for common queries
CREATE INDEX IF NOT EXISTS idx_pipeline_runs_name ON pipeline_runs(pipeline_name);
CREATE INDEX IF NOT EXISTS idx_pipeline_runs_status ON pipeline_runs(status);
CREATE INDEX IF NOT EXISTS idx_pipeline_runs_start_time ON pipeline_runs(start_time DESC);
CREATE INDEX IF NOT EXISTS idx_stage_runs_pipeline ON stage_runs(pipeline_run_id);
CREATE INDEX IF NOT EXISTS idx_stage_runs_status ON stage_runs(status);
CREATE INDEX IF NOT EXISTS idx_job_runs_stage ON job_runs(stage_run_id);
CREATE INDEX IF NOT EXISTS idx_job_runs_status ON job_runs(status);

-- Create function to update updated_at timestamp
CREATE OR REPLACE FUNCTION update_updated_at_column()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = CURRENT_TIMESTAMP;
RETURN NEW;
END;
$$ language 'plpgsql';

-- Create trigger for pipelines table
CREATE TRIGGER update_pipelines_updated_at
    BEFORE UPDATE ON pipelines
    FOR EACH ROW
    EXECUTE FUNCTION update_updated_at_column();

-- Insert sample data for development/testing
-- Sample pipeline
INSERT INTO pipelines (name, description)
VALUES
    ('default', 'Default build pipeline for nightly builds'),
    ('release', 'Release pipeline for production deployments'),
    ('hotfix', 'Emergency hotfix pipeline')
    ON CONFLICT (name) DO NOTHING;

-- Comments for documentation
COMMENT ON TABLE pipelines IS 'Stores pipeline definitions';
COMMENT ON TABLE pipeline_runs IS 'Stores individual pipeline execution runs';
COMMENT ON TABLE stage_runs IS 'Stores stage executions within a pipeline run';
COMMENT ON TABLE job_runs IS 'Stores job executions within a stage';

COMMENT ON COLUMN pipeline_runs.run_no IS 'Sequential run number for this pipeline';
COMMENT ON COLUMN pipeline_runs.status IS 'Execution status: INITIALIZING, RUNNING, SUCCESS, FAILED, CANCELLED';
COMMENT ON COLUMN pipeline_runs.git_hash IS 'Git commit hash used for this run';
COMMENT ON COLUMN stage_runs.stage_order IS 'Execution order of this stage in the pipeline';
COMMENT ON COLUMN job_runs.logs IS 'Execution logs from the Docker container';

-- Grant permissions (if using different database users)
-- GRANT ALL PRIVILEGES ON ALL TABLES IN SCHEMA public TO cicd;
-- GRANT ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA public TO cicd;

-- Print success message
DO $$
BEGIN
    RAISE NOTICE 'CI/CD database schema initialized successfully!';
END $$;