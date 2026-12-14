CREATE TABLE joelfinance.auth_sessions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    last_used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_auth_sessions_user ON joelfinance.auth_sessions (user_id);

CREATE TABLE joelfinance.project_categories (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    name VARCHAR(120) NOT NULL,
    system_category BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    UNIQUE (user_id, name)
);

CREATE TABLE joelfinance.projects (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    category_id UUID REFERENCES joelfinance.project_categories (id),
    name VARCHAR(160) NOT NULL,
    description VARCHAR(4000),
    color VARCHAR(16) NOT NULL DEFAULT '#FF8A00',
    icon VARCHAR(60) NOT NULL DEFAULT 'folder',
    start_date DATE,
    deadline DATE,
    priority VARCHAR(20) NOT NULL,
    status VARCHAR(30) NOT NULL,
    estimated_budget NUMERIC(19, 2) NOT NULL DEFAULT 0,
    currency VARCHAR(3) NOT NULL DEFAULT 'NAD',
    notes VARCHAR(4000),
    objectives VARCHAR(4000),
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_projects_user ON joelfinance.projects (user_id, status);

CREATE TABLE joelfinance.project_tags (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    name VARCHAR(60) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    UNIQUE (user_id, name)
);

CREATE TABLE joelfinance.project_tag_assignments (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES joelfinance.projects (id) ON DELETE CASCADE,
    tag_id UUID NOT NULL REFERENCES joelfinance.project_tags (id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    UNIQUE (project_id, tag_id)
);

CREATE TABLE joelfinance.task_recurrence_schedules (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    project_id UUID REFERENCES joelfinance.projects (id) ON DELETE SET NULL,
    title VARCHAR(200) NOT NULL,
    description VARCHAR(4000),
    category VARCHAR(120),
    priority VARCHAR(20) NOT NULL,
    frequency VARCHAR(20) NOT NULL,
    day_of_week INTEGER,
    day_of_month INTEGER,
    interval_days INTEGER,
    status VARCHAR(20) NOT NULL,
    next_date DATE,
    estimated_minutes INTEGER,
    notes VARCHAR(4000),
    tags VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE joelfinance.tasks (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    project_id UUID REFERENCES joelfinance.projects (id) ON DELETE CASCADE,
    schedule_id UUID REFERENCES joelfinance.task_recurrence_schedules (id) ON DELETE SET NULL,
    title VARCHAR(200) NOT NULL,
    description VARCHAR(4000),
    category VARCHAR(120),
    start_date DATE,
    due_date DATE,
    occurrence_date DATE,
    priority VARCHAR(20) NOT NULL,
    status VARCHAR(30) NOT NULL,
    estimated_minutes INTEGER,
    actual_minutes INTEGER NOT NULL DEFAULT 0,
    progress_percent NUMERIC(5, 2) NOT NULL DEFAULT 0,
    manual_progress BOOLEAN NOT NULL DEFAULT TRUE,
    notes VARCHAR(4000),
    tags VARCHAR(500),
    my_day BOOLEAN NOT NULL DEFAULT FALSE,
    completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE UNIQUE INDEX uq_task_occurrence ON joelfinance.tasks (schedule_id, occurrence_date) WHERE schedule_id IS NOT NULL AND occurrence_date IS NOT NULL;
CREATE INDEX idx_tasks_user_status ON joelfinance.tasks (user_id, status);
CREATE INDEX idx_tasks_due ON joelfinance.tasks (user_id, due_date);

CREATE TABLE joelfinance.task_subtasks (
    id UUID PRIMARY KEY,
    task_id UUID NOT NULL REFERENCES joelfinance.tasks (id) ON DELETE CASCADE,
    title VARCHAR(200) NOT NULL,
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE joelfinance.task_checklists (
    id UUID PRIMARY KEY,
    task_id UUID NOT NULL REFERENCES joelfinance.tasks (id) ON DELETE CASCADE,
    label VARCHAR(200) NOT NULL,
    done BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE joelfinance.task_dependencies (
    id UUID PRIMARY KEY,
    task_id UUID NOT NULL REFERENCES joelfinance.tasks (id) ON DELETE CASCADE,
    depends_on_id UUID NOT NULL REFERENCES joelfinance.tasks (id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    UNIQUE (task_id, depends_on_id),
    CHECK (task_id <> depends_on_id)
);

CREATE TABLE joelfinance.project_milestones (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES joelfinance.projects (id) ON DELETE CASCADE,
    name VARCHAR(160) NOT NULL,
    description VARCHAR(2000),
    target_date DATE,
    status VARCHAR(30) NOT NULL,
    completed_on DATE,
    notes VARCHAR(2000),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE joelfinance.project_expenses (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES joelfinance.projects (id) ON DELETE CASCADE,
    description VARCHAR(200) NOT NULL,
    amount NUMERIC(19, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    category VARCHAR(120),
    transaction_date DATE NOT NULL,
    payment_method VARCHAR(32) NOT NULL,
    notes VARCHAR(2000),
    finance_expense_id UUID,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CHECK (amount >= 0)
);

CREATE TABLE joelfinance.project_notes (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES joelfinance.projects (id) ON DELETE CASCADE,
    task_id UUID REFERENCES joelfinance.tasks (id) ON DELETE SET NULL,
    title VARCHAR(200) NOT NULL,
    content VARCHAR(8000) NOT NULL,
    tags VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE joelfinance.project_attachments (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES joelfinance.projects (id) ON DELETE CASCADE,
    task_id UUID REFERENCES joelfinance.tasks (id) ON DELETE SET NULL,
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    size_bytes BIGINT NOT NULL,
    storage_key VARCHAR(400) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE joelfinance.project_activities (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    project_id UUID REFERENCES joelfinance.projects (id) ON DELETE CASCADE,
    task_id UUID,
    action VARCHAR(40) NOT NULL,
    description VARCHAR(500) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_project_activities_project ON joelfinance.project_activities (project_id, created_at DESC);

CREATE TABLE joelfinance.project_notifications (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    title VARCHAR(160) NOT NULL,
    body VARCHAR(500) NOT NULL,
    type VARCHAR(40) NOT NULL,
    read_flag BOOLEAN NOT NULL DEFAULT FALSE,
    notice_date DATE,
    entity_id UUID,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE UNIQUE INDEX uq_project_notice ON joelfinance.project_notifications (user_id, type, entity_id, notice_date)
    WHERE entity_id IS NOT NULL AND notice_date IS NOT NULL;
