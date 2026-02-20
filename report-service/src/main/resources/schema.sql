CREATE TABLE IF NOT EXISTS pipeline_runs (
    id             BIGSERIAL PRIMARY KEY,
    pipeline_name  VARCHAR(255) NOT NULL,
    run_number     INTEGER NOT NULL,
    status         VARCHAR(50)  NOT NULL,
    git_repo       VARCHAR(500) NOT NULL,
    git_branch     VARCHAR(255) NOT NULL,
    git_hash       VARCHAR(255) NOT NULL,
    start_time     TIMESTAMPTZ,
    end_time       TIMESTAMPTZ,
    UNIQUE(pipeline_name, run_number)
);

CREATE TABLE IF NOT EXISTS stage_executions (
    id               BIGSERIAL PRIMARY KEY,
    pipeline_run_id  BIGINT       NOT NULL REFERENCES pipeline_runs(id),
    stage_name       VARCHAR(255) NOT NULL,
    status           VARCHAR(50)  NOT NULL,
    start_time       TIMESTAMPTZ,
    end_time         TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS job_executions (
    id                  BIGSERIAL PRIMARY KEY,
    stage_execution_id  BIGINT       NOT NULL REFERENCES stage_executions(id),
    job_name            VARCHAR(255) NOT NULL,
    status              VARCHAR(50)  NOT NULL,
    start_time          TIMESTAMPTZ,
    end_time            TIMESTAMPTZ
);
