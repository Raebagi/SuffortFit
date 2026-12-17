-- H2 2.4.240 retains the schema connection in constant IN sets used by CHECK constraints.
CREATE TABLE data_source (
    id uuid PRIMARY KEY,
    name text NOT NULL,
    base_url text NOT NULL,
    enabled boolean NOT NULL,
    last_successful_sync_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    updated_at timestamp with time zone NOT NULL DEFAULT now()
);

CREATE TABLE ingestion_run (
    id uuid PRIMARY KEY,
    source_id uuid NOT NULL REFERENCES data_source (id),
    started_at timestamp with time zone NOT NULL,
    finished_at timestamp with time zone,
    status text NOT NULL CHECK (ARRAY_CONTAINS(ARRAY['RUNNING','SUCCEEDED','PARTIAL','FAILED'], status)),
    processed_count integer NOT NULL DEFAULT 0 CHECK (processed_count >= 0),
    failed_count integer NOT NULL DEFAULT 0 CHECK (failed_count >= 0),
    error_code text,
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    updated_at timestamp with time zone NOT NULL DEFAULT now()
);

CREATE TABLE program (
    id uuid PRIMARY KEY,
    source_id uuid NOT NULL REFERENCES data_source (id),
    external_id text NOT NULL,
    current_version_id uuid,
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    updated_at timestamp with time zone NOT NULL DEFAULT now(),
    UNIQUE (source_id, external_id)
);

CREATE TABLE program_version (
    id uuid PRIMARY KEY,
    program_id uuid NOT NULL REFERENCES program (id),
    version_number integer NOT NULL CHECK (version_number >= 1),
    content_hash text NOT NULL,
    title text NOT NULL,
    agency text NOT NULL,
    category text NOT NULL,
    summary text,
    benefit_text text,
    raw_text text NOT NULL,
    official_url text NOT NULL,
    application_url text,
    period_type text NOT NULL CHECK (ARRAY_CONTAINS(ARRAY['FIXED','ROLLING','UNKNOWN'], period_type)),
    start_date date,
    end_date date,
    starts_at timestamp with time zone,
    ends_at timestamp with time zone,
    timezone text NOT NULL,
    period_raw_text text,
    verification_status text NOT NULL CHECK (ARRAY_CONTAINS(ARRAY['DRAFT','REVIEWED'], verification_status)),
    requirements_complete boolean NOT NULL DEFAULT false,
    last_verified_at timestamp with time zone,
    period_checked_at timestamp with time zone,
    period_check_result varchar(20) CHECK (period_check_result IS NULL OR ARRAY_CONTAINS(ARRAY['MATCHED','CHANGED','UNREADABLE','UNAVAILABLE'], period_check_result)),
    period_attempted_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    UNIQUE (program_id, version_number),
    UNIQUE (program_id, id)
);

ALTER TABLE program ADD FOREIGN KEY (id, current_version_id)
    REFERENCES program_version (program_id, id);
CREATE INDEX program_version_category_idx ON program_version (category, created_at, id);

CREATE TABLE evidence_chunk (
    id uuid PRIMARY KEY,
    program_version_id uuid NOT NULL REFERENCES program_version (id),
    ordinal integer NOT NULL CHECK (ordinal >= 1),
    text text NOT NULL,
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    UNIQUE (program_version_id, ordinal),
    UNIQUE (program_version_id, id)
);

CREATE TABLE eligibility_node (
    id uuid PRIMARY KEY,
    program_version_id uuid NOT NULL REFERENCES program_version (id),
    parent_id uuid,
    ordinal integer NOT NULL CHECK (ordinal >= 1),
    node_type text NOT NULL CHECK (ARRAY_CONTAINS(ARRAY['ALL','ANY','RULE'], node_type)),
    field_key text,
    operator text,
    value_json json,
    evidence_chunk_id uuid,
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    UNIQUE (program_version_id, id),
    FOREIGN KEY (program_version_id, parent_id) REFERENCES eligibility_node (program_version_id, id),
    FOREIGN KEY (program_version_id, evidence_chunk_id) REFERENCES evidence_chunk (program_version_id, id),
    CHECK (parent_id <> id),
    CHECK ((node_type = 'RULE' AND field_key IS NOT NULL AND operator IS NOT NULL
            AND value_json IS NOT NULL AND value_json <> JSON 'null' AND evidence_chunk_id IS NOT NULL)
        OR (ARRAY_CONTAINS(ARRAY['ALL','ANY'], node_type) AND field_key IS NULL AND operator IS NULL AND value_json IS NULL))
);
ALTER TABLE eligibility_node ADD root_version_id uuid GENERATED ALWAYS AS (CASE WHEN parent_id IS NULL THEN program_version_id END);
CREATE UNIQUE INDEX eligibility_single_root ON eligibility_node (root_version_id);

CREATE TABLE program_document (
    id uuid PRIMARY KEY,
    program_version_id uuid NOT NULL REFERENCES program_version (id),
    name text NOT NULL,
    description text,
    required boolean,
    evidence_chunk_id uuid NOT NULL,
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    FOREIGN KEY (program_version_id, evidence_chunk_id) REFERENCES evidence_chunk (program_version_id, id)
);

CREATE TABLE program_step (
    id uuid PRIMARY KEY,
    program_version_id uuid NOT NULL REFERENCES program_version (id),
    ordinal integer NOT NULL CHECK (ordinal >= 1),
    title text NOT NULL,
    description text,
    url text,
    evidence_chunk_id uuid NOT NULL,
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    UNIQUE (program_version_id, ordinal),
    FOREIGN KEY (program_version_id, evidence_chunk_id) REFERENCES evidence_chunk (program_version_id, id)
);

CREATE TABLE region (
    code text PRIMARY KEY,
    parent_code text REFERENCES region (code),
    name text NOT NULL,
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    updated_at timestamp with time zone NOT NULL DEFAULT now()
);

CREATE TABLE program_region (
    program_version_id uuid NOT NULL REFERENCES program_version (id),
    region_code text NOT NULL REFERENCES region (code),
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    PRIMARY KEY (program_version_id, region_code)
);
CREATE INDEX program_region_region_idx ON program_region (region_code, program_version_id);
CREATE TABLE consultation_session (
    id uuid PRIMARY KEY,
    token_hash varchar(255) NOT NULL UNIQUE,
    profile_version integer NOT NULL CHECK (profile_version >= 1),
    privacy_version varchar(255) NOT NULL,
    consented_at timestamp with time zone NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    created_at timestamp with time zone NOT NULL,
    CHECK (expires_at > created_at)
);
CREATE INDEX consultation_session_expiry_idx ON consultation_session (expires_at);

CREATE TABLE sample_checklist (
    session_id uuid NOT NULL REFERENCES consultation_session(id) ON DELETE CASCADE,
    program_key varchar(32) NOT NULL,
    PRIMARY KEY (session_id, program_key),
    version integer NOT NULL CHECK (version >= 1)
);
CREATE TABLE sample_checklist_done (
    session_id uuid NOT NULL,
    program_key varchar(32) NOT NULL,
    item_key varchar(32) NOT NULL,
    PRIMARY KEY (session_id, program_key, item_key),
    FOREIGN KEY (session_id, program_key) REFERENCES sample_checklist(session_id, program_key) ON DELETE CASCADE
);

CREATE TABLE message (
    id uuid PRIMARY KEY,
    session_id uuid NOT NULL REFERENCES consultation_session (id) ON DELETE CASCADE,
    role varchar(16) NOT NULL CHECK (ARRAY_CONTAINS(ARRAY['USER', 'ASSISTANT'], role)),
    notice_version_id uuid REFERENCES program_version(id),
    guided_state text,
    model_unavailable boolean NOT NULL DEFAULT FALSE,
    content varchar(2000) NOT NULL CHECK (char_length(content) >= 1),
    processing_status varchar(16) NOT NULL CHECK (ARRAY_CONTAINS(ARRAY['PENDING', 'SUCCEEDED', 'FAILED'], processing_status)),
    created_at timestamp with time zone NOT NULL
);
CREATE INDEX message_session_order_idx ON message (session_id, created_at, id);

CREATE TABLE chat_turn_request (
    session_id uuid NOT NULL REFERENCES consultation_session(id) ON DELETE CASCADE,
    request_key uuid NOT NULL,
    responding_to uuid,
    user_id uuid NOT NULL REFERENCES message(id) ON DELETE CASCADE,
    reply_id uuid REFERENCES message(id) ON DELETE CASCADE,
    PRIMARY KEY (session_id, request_key)
);

CREATE TABLE application (
    id uuid PRIMARY KEY,
    session_id uuid NOT NULL REFERENCES consultation_session(id) ON DELETE CASCADE,
    program_version_id uuid NOT NULL REFERENCES program_version(id) ON DELETE CASCADE,
    status varchar(32) NOT NULL CHECK (ARRAY_CONTAINS(ARRAY['PREPARING', 'SUBMITTED_BY_USER', 'CANCELLED'], status)),
    revision integer NOT NULL,
    explicitly_started boolean NOT NULL DEFAULT false,
    UNIQUE (session_id, program_version_id)
);

CREATE TABLE profile_fact (
    id uuid PRIMARY KEY,
    session_id uuid NOT NULL REFERENCES consultation_session(id) ON DELETE CASCADE,
    field_key varchar(64) NOT NULL,
    value_json json,
    state varchar(16) NOT NULL CHECK (ARRAY_CONTAINS(ARRAY['PROPOSED','CONFIRMED','SKIPPED','UNKNOWN'], state)),
    source_message_id uuid REFERENCES message(id) ON DELETE SET NULL,
    confirmed_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (session_id, field_key)
);


CREATE TABLE rent_notice_answers (
    session_id uuid PRIMARY KEY REFERENCES consultation_session(id) ON DELETE CASCADE,
    revision integer NOT NULL,
    birth_year integer,
    skip_year boolean NOT NULL,
    separate_household varchar(7),
    owns_home varchar(7)
);

CREATE TABLE official_review_snapshot (
    session_id uuid NOT NULL REFERENCES consultation_session(id) ON DELETE CASCADE,
    revision integer NOT NULL,
    profile_version integer NOT NULL,
    notice_version uuid NOT NULL REFERENCES program_version(id),
    result_status varchar(64) NOT NULL,
    reasons varchar(2000) NOT NULL,
    evaluated_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY(session_id, notice_version, revision)
);

CREATE TABLE interview_answer (
    session_id uuid NOT NULL REFERENCES consultation_session(id) ON DELETE CASCADE,
    field_key varchar(24) NOT NULL,
    answer varchar(8) NOT NULL,
    revision integer NOT NULL,
    PRIMARY KEY(session_id, field_key)
);

CREATE TABLE notice_discovery_candidate (
    source_id uuid NOT NULL REFERENCES data_source(id),
    external_id varchar(64) NOT NULL,
    title text NOT NULL,
    official_url text NOT NULL,
    review_state varchar(16) NOT NULL DEFAULT 'PENDING' CHECK (ARRAY_CONTAINS(ARRAY['PENDING','SELECTED','EXCLUDED','PUBLISHED'], review_state)),
    revision integer NOT NULL DEFAULT 1,
    first_seen_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_seen_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY(source_id, external_id)
);

CREATE TABLE document_preparation (
    session_id uuid NOT NULL REFERENCES consultation_session(id) ON DELETE CASCADE,
    document_id uuid NOT NULL REFERENCES program_document(id) ON DELETE CASCADE,
    prepared boolean NOT NULL,
    revision integer NOT NULL CHECK (revision > 0),
    PRIMARY KEY(session_id, document_id)
);

CREATE TABLE step_preparation (
    session_id uuid NOT NULL REFERENCES consultation_session(id) ON DELETE CASCADE,
    step_id uuid NOT NULL REFERENCES program_step(id) ON DELETE CASCADE,
    prepared boolean NOT NULL,
    revision integer NOT NULL CHECK (revision > 0),
    PRIMARY KEY(session_id, step_id)
);

CREATE TABLE chat_send_window (
    session_id uuid PRIMARY KEY REFERENCES consultation_session(id) ON DELETE CASCADE,
    started_at timestamp with time zone NOT NULL,
    sends integer NOT NULL CHECK (sends > 0)
);

CREATE TABLE ansan_notice_index (
    board varchar(8) NOT NULL,
    notice_number varchar(12) NOT NULL,
    published_on date NOT NULL,
    title text NOT NULL,
    search_title text NOT NULL,
    collected_at timestamp with time zone NOT NULL,
    PRIMARY KEY (board, notice_number)
);
CREATE INDEX ansan_notice_date ON ansan_notice_index(published_on DESC, notice_number DESC);

CREATE TABLE ansan_body (
    source_board varchar(8) NOT NULL,
    source_number varchar(12) NOT NULL,
    source_title text NOT NULL,
    checked_at timestamp with time zone NOT NULL,
    candidate boolean NOT NULL,
    evidence text NOT NULL,
    conditions_json text NOT NULL,
    document_items text NOT NULL DEFAULT '[]',
    PRIMARY KEY (source_board, source_number)
);

CREATE TABLE candidate_document_check (
    session_id uuid NOT NULL REFERENCES consultation_session(id) ON DELETE CASCADE,
    board varchar(8) NOT NULL,
    notice_number varchar(12) NOT NULL,
    revision timestamp with time zone NOT NULL,
    position_no integer NOT NULL CHECK (position_no >= 0),
    PRIMARY KEY (session_id, board, notice_number, revision, position_no)
);
