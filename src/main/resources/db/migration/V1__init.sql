CREATE SCHEMA IF NOT EXISTS joelfinance;

CREATE TABLE joelfinance.users (
    id UUID PRIMARY KEY,
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    role VARCHAR(32) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE joelfinance.revoked_tokens (
    id UUID PRIMARY KEY,
    jti VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_revoked_tokens_expires ON joelfinance.revoked_tokens (expires_at);

CREATE TABLE joelfinance.finance_profiles (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL UNIQUE REFERENCES joelfinance.users (id),
    currency VARCHAR(3) NOT NULL DEFAULT 'NAD',
    monthly_income NUMERIC(19, 2) NOT NULL DEFAULT 0,
    frequency VARCHAR(32) NOT NULL DEFAULT 'MONTHLY',
    payment_day INTEGER,
    second_payment_day INTEGER,
    is_fixed BOOLEAN NOT NULL DEFAULT TRUE,
    pocket_money_monthly NUMERIC(19, 2) NOT NULL DEFAULT 0,
    monthly_savings NUMERIC(19, 2) NOT NULL DEFAULT 0,
    setup_completed BOOLEAN NOT NULL DEFAULT FALSE,
    auto_confirm_income BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE joelfinance.income_sources (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    name VARCHAR(160) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    default_amount NUMERIC(19, 2) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    notes VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_income_sources_user ON joelfinance.income_sources (user_id);

CREATE TABLE joelfinance.income_schedules (
    id UUID PRIMARY KEY,
    source_id UUID NOT NULL REFERENCES joelfinance.income_sources (id),
    frequency VARCHAR(32) NOT NULL,
    amount NUMERIC(19, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    day_of_month INTEGER,
    day_of_week INTEGER,
    second_day_of_month INTEGER,
    interval_days INTEGER,
    start_date DATE NOT NULL,
    end_date DATE,
    status VARCHAR(32) NOT NULL,
    auto_confirm BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_income_schedule_amount CHECK (amount > 0)
);
CREATE INDEX idx_income_schedules_source ON joelfinance.income_schedules (source_id);
CREATE INDEX idx_income_schedules_status ON joelfinance.income_schedules (status);

CREATE TABLE joelfinance.income_transactions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    source_id UUID NOT NULL REFERENCES joelfinance.income_sources (id),
    schedule_id UUID REFERENCES joelfinance.income_schedules (id),
    occurrence_date DATE NOT NULL,
    amount NUMERIC(19, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    status VARCHAR(32) NOT NULL,
    description VARCHAR(200) NOT NULL,
    notes VARCHAR(1000),
    overridden BOOLEAN NOT NULL DEFAULT FALSE,
    confirmed_at TIMESTAMPTZ,
    transfer_ref VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_income_occurrence UNIQUE (schedule_id, occurrence_date),
    CONSTRAINT chk_income_tx_amount CHECK (amount > 0)
);
CREATE INDEX idx_income_tx_user_date ON joelfinance.income_transactions (user_id, occurrence_date);
CREATE INDEX idx_income_tx_status ON joelfinance.income_transactions (status);

CREATE TABLE joelfinance.expense_categories (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    name VARCHAR(120) NOT NULL,
    icon VARCHAR(64) NOT NULL,
    color VARCHAR(16) NOT NULL,
    system_category BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_category_name UNIQUE (user_id, name)
);
CREATE INDEX idx_categories_user ON joelfinance.expense_categories (user_id);

CREATE TABLE joelfinance.expenses (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    category_id UUID NOT NULL REFERENCES joelfinance.expense_categories (id),
    name VARCHAR(160) NOT NULL,
    amount NUMERIC(19, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    payment_method VARCHAR(32) NOT NULL,
    description VARCHAR(1000),
    recurring BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    notes VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_expense_amount CHECK (amount >= 0)
);
CREATE INDEX idx_expenses_user ON joelfinance.expenses (user_id);
CREATE INDEX idx_expenses_category ON joelfinance.expenses (category_id);

CREATE TABLE joelfinance.expense_schedules (
    id UUID PRIMARY KEY,
    expense_id UUID NOT NULL REFERENCES joelfinance.expenses (id),
    frequency VARCHAR(32) NOT NULL,
    amount NUMERIC(19, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    payment_method VARCHAR(32) NOT NULL,
    day_of_month INTEGER,
    day_of_week INTEGER,
    second_day_of_month INTEGER,
    interval_days INTEGER,
    start_date DATE NOT NULL,
    end_date DATE,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_expense_schedule_amount CHECK (amount >= 0)
);
CREATE INDEX idx_expense_schedules_expense ON joelfinance.expense_schedules (expense_id);
CREATE INDEX idx_expense_schedules_status ON joelfinance.expense_schedules (status);

CREATE TABLE joelfinance.expense_transactions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    expense_id UUID NOT NULL REFERENCES joelfinance.expenses (id),
    schedule_id UUID REFERENCES joelfinance.expense_schedules (id),
    category_id UUID NOT NULL REFERENCES joelfinance.expense_categories (id),
    occurrence_date DATE NOT NULL,
    amount NUMERIC(19, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    status VARCHAR(32) NOT NULL,
    payment_method VARCHAR(32) NOT NULL,
    description VARCHAR(200) NOT NULL,
    notes VARCHAR(1000),
    overridden BOOLEAN NOT NULL DEFAULT FALSE,
    paid_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_expense_occurrence UNIQUE (schedule_id, occurrence_date),
    CONSTRAINT chk_expense_tx_amount CHECK (amount >= 0)
);
CREATE INDEX idx_expense_tx_user_date ON joelfinance.expense_transactions (user_id, occurrence_date);
CREATE INDEX idx_expense_tx_category ON joelfinance.expense_transactions (category_id);
CREATE INDEX idx_expense_tx_status ON joelfinance.expense_transactions (status);

CREATE TABLE joelfinance.pocket_money_allocations (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    year INTEGER NOT NULL,
    month INTEGER NOT NULL,
    allocated_amount NUMERIC(19, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    notes VARCHAR(1000),
    overridden BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_pocket_month UNIQUE (user_id, year, month),
    CONSTRAINT chk_pocket_month CHECK (month BETWEEN 1 AND 12),
    CONSTRAINT chk_pocket_amount CHECK (allocated_amount >= 0)
);

CREATE TABLE joelfinance.pocket_money_transactions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    allocation_id UUID NOT NULL REFERENCES joelfinance.pocket_money_allocations (id),
    amount NUMERIC(19, 2) NOT NULL,
    description VARCHAR(200) NOT NULL,
    spent_date DATE NOT NULL,
    notes VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_pocket_spend CHECK (amount > 0)
);
CREATE INDEX idx_pocket_tx_allocation ON joelfinance.pocket_money_transactions (allocation_id);
CREATE INDEX idx_pocket_tx_user_date ON joelfinance.pocket_money_transactions (user_id, spent_date);

CREATE TABLE joelfinance.savings_goals (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    name VARCHAR(160) NOT NULL,
    account_name VARCHAR(160),
    target_amount NUMERIC(19, 2) NOT NULL,
    monthly_target NUMERIC(19, 2) NOT NULL DEFAULT 0,
    target_date DATE,
    currency VARCHAR(3) NOT NULL,
    status VARCHAR(32) NOT NULL,
    notes VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_savings_target CHECK (target_amount >= 0)
);
CREATE INDEX idx_savings_goals_user ON joelfinance.savings_goals (user_id);

CREATE TABLE joelfinance.savings_contributions (
    id UUID PRIMARY KEY,
    goal_id UUID NOT NULL REFERENCES joelfinance.savings_goals (id),
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    amount NUMERIC(19, 2) NOT NULL,
    contribution_date DATE NOT NULL,
    confirmed BOOLEAN NOT NULL DEFAULT FALSE,
    confirmed_at TIMESTAMPTZ,
    notes VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_contribution_amount CHECK (amount > 0)
);
CREATE INDEX idx_contributions_goal ON joelfinance.savings_contributions (goal_id);
CREATE INDEX idx_contributions_user_date ON joelfinance.savings_contributions (user_id, contribution_date);

CREATE TABLE joelfinance.monthly_budgets (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    category_id UUID NOT NULL REFERENCES joelfinance.expense_categories (id),
    year INTEGER NOT NULL,
    month INTEGER NOT NULL,
    amount NUMERIC(19, 2) NOT NULL,
    notes VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_budget_month UNIQUE (user_id, category_id, year, month),
    CONSTRAINT chk_budget_month CHECK (month BETWEEN 1 AND 12),
    CONSTRAINT chk_budget_amount CHECK (amount >= 0)
);

CREATE TABLE joelfinance.financial_monthly_summaries (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    year INTEGER NOT NULL,
    month INTEGER NOT NULL,
    currency VARCHAR(3) NOT NULL,
    total_expected_income NUMERIC(19, 2) NOT NULL,
    total_received_income NUMERIC(19, 2) NOT NULL,
    total_paid_expenses NUMERIC(19, 2) NOT NULL,
    total_committed_unpaid NUMERIC(19, 2) NOT NULL,
    pocket_allocated NUMERIC(19, 2) NOT NULL,
    pocket_spent NUMERIC(19, 2) NOT NULL,
    savings_allocated NUMERIC(19, 2) NOT NULL,
    savings_confirmed NUMERIC(19, 2) NOT NULL,
    unallocated NUMERIC(19, 2) NOT NULL,
    actual_cash NUMERIC(19, 2) NOT NULL,
    projected_remaining NUMERIC(19, 2) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_monthly_summary UNIQUE (user_id, year, month)
);

CREATE TABLE joelfinance.forex_accounts (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    name VARCHAR(160) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    starting_balance NUMERIC(19, 2) NOT NULL,
    starting_date DATE NOT NULL,
    strategy_name VARCHAR(160),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_forex_start CHECK (starting_balance >= 0)
);
CREATE INDEX idx_forex_accounts_user ON joelfinance.forex_accounts (user_id);

CREATE TABLE joelfinance.forex_settings (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL UNIQUE REFERENCES joelfinance.forex_accounts (id),
    daily_profit_target NUMERIC(19, 2) NOT NULL DEFAULT 0,
    daily_max_loss NUMERIC(19, 2) NOT NULL DEFAULT 0,
    weekly_profit_target NUMERIC(19, 2) NOT NULL DEFAULT 0,
    monthly_profit_target NUMERIC(19, 2) NOT NULL DEFAULT 0,
    annual_profit_target NUMERIC(19, 2) NOT NULL DEFAULT 0,
    trading_days_per_week INTEGER NOT NULL DEFAULT 5,
    growth_method VARCHAR(32) NOT NULL DEFAULT 'FIXED',
    daily_growth_percent NUMERIC(8, 4) NOT NULL DEFAULT 0,
    ultimate_target NUMERIC(19, 2) NOT NULL DEFAULT 1000000,
    reinvest_percent NUMERIC(8, 2) NOT NULL DEFAULT 70,
    savings_percent NUMERIC(8, 2) NOT NULL DEFAULT 20,
    withdrawal_percent NUMERIC(8, 2) NOT NULL DEFAULT 10,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_trading_days CHECK (trading_days_per_week BETWEEN 1 AND 7),
    CONSTRAINT chk_alloc_percents CHECK (reinvest_percent + savings_percent + withdrawal_percent = 100)
);

CREATE TABLE joelfinance.forex_daily_journals (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES joelfinance.forex_accounts (id),
    journal_date DATE NOT NULL,
    opening_balance NUMERIC(19, 2) NOT NULL,
    profit NUMERIC(19, 2) NOT NULL DEFAULT 0,
    loss NUMERIC(19, 2) NOT NULL DEFAULT 0,
    fees NUMERIC(19, 2) NOT NULL DEFAULT 0,
    deposits NUMERIC(19, 2) NOT NULL DEFAULT 0,
    withdrawals NUMERIC(19, 2) NOT NULL DEFAULT 0,
    adjustments NUMERIC(19, 2) NOT NULL DEFAULT 0,
    net_result NUMERIC(19, 2) NOT NULL,
    closing_balance NUMERIC(19, 2) NOT NULL,
    daily_target NUMERIC(19, 2) NOT NULL DEFAULT 0,
    target_status VARCHAR(32) NOT NULL,
    notes VARCHAR(2000),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_forex_journal_day UNIQUE (account_id, journal_date),
    CONSTRAINT chk_journal_non_negative CHECK (
        profit >= 0 AND loss >= 0 AND fees >= 0 AND deposits >= 0 AND withdrawals >= 0
    )
);
CREATE INDEX idx_forex_journal_account_date ON joelfinance.forex_daily_journals (account_id, journal_date);

CREATE TABLE joelfinance.forex_transactions (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES joelfinance.forex_accounts (id),
    journal_id UUID REFERENCES joelfinance.forex_daily_journals (id),
    txn_type VARCHAR(32) NOT NULL,
    amount NUMERIC(19, 2) NOT NULL,
    txn_date DATE NOT NULL,
    notes VARCHAR(1000),
    transfer_ref VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_forex_tx_account_date ON joelfinance.forex_transactions (account_id, txn_date);

CREATE TABLE joelfinance.forex_targets (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES joelfinance.forex_accounts (id),
    period VARCHAR(32) NOT NULL,
    target_amount NUMERIC(19, 2) NOT NULL,
    effective_from DATE NOT NULL,
    notes VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_forex_target CHECK (target_amount >= 0)
);
CREATE INDEX idx_forex_targets_account ON joelfinance.forex_targets (account_id);

CREATE TABLE joelfinance.forex_milestones (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES joelfinance.forex_accounts (id),
    name VARCHAR(120) NOT NULL,
    target_amount NUMERIC(19, 2) NOT NULL,
    achieved BOOLEAN NOT NULL DEFAULT FALSE,
    achieved_date DATE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    custom_milestone BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_milestone_amount UNIQUE (account_id, target_amount)
);
CREATE INDEX idx_milestones_account ON joelfinance.forex_milestones (account_id);

CREATE TABLE joelfinance.forex_profit_allocations (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES joelfinance.forex_accounts (id),
    total_profit NUMERIC(19, 2) NOT NULL,
    reinvested_amount NUMERIC(19, 2) NOT NULL,
    savings_amount NUMERIC(19, 2) NOT NULL,
    withdrawal_amount NUMERIC(19, 2) NOT NULL,
    period_start DATE NOT NULL,
    period_end DATE NOT NULL,
    confirmed BOOLEAN NOT NULL DEFAULT TRUE,
    notes VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_allocation_profit CHECK (total_profit >= 0)
);
CREATE INDEX idx_allocations_account ON joelfinance.forex_profit_allocations (account_id);

CREATE TABLE joelfinance.forex_projection_scenarios (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES joelfinance.forex_accounts (id),
    name VARCHAR(120) NOT NULL,
    scenario_type VARCHAR(32) NOT NULL,
    starting_balance NUMERIC(19, 2) NOT NULL,
    daily_percent NUMERIC(8, 4) NOT NULL DEFAULT 0,
    fixed_daily_profit NUMERIC(19, 2) NOT NULL DEFAULT 0,
    trading_days_per_week INTEGER NOT NULL DEFAULT 5,
    expected_losing_days_per_month INTEGER NOT NULL DEFAULT 0,
    average_losing_amount NUMERIC(19, 2) NOT NULL DEFAULT 0,
    monthly_deposits NUMERIC(19, 2) NOT NULL DEFAULT 0,
    monthly_withdrawals NUMERIC(19, 2) NOT NULL DEFAULT 0,
    compounding BOOLEAN NOT NULL DEFAULT FALSE,
    notes VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_scenarios_account ON joelfinance.forex_projection_scenarios (account_id);

CREATE TABLE joelfinance.notifications (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    title VARCHAR(200) NOT NULL,
    body VARCHAR(1000) NOT NULL,
    type VARCHAR(64) NOT NULL,
    read_flag BOOLEAN NOT NULL DEFAULT FALSE,
    entity_type VARCHAR(64),
    entity_id UUID,
    notice_date DATE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_notifications_user ON joelfinance.notifications (user_id, read_flag, created_at);
CREATE UNIQUE INDEX uq_notification_once
    ON joelfinance.notifications (user_id, type, entity_id, notice_date)
    WHERE entity_id IS NOT NULL AND notice_date IS NOT NULL;

CREATE TABLE joelfinance.audit_logs (
    id UUID PRIMARY KEY,
    user_id UUID REFERENCES joelfinance.users (id),
    action VARCHAR(64) NOT NULL,
    entity_type VARCHAR(64) NOT NULL,
    entity_id UUID,
    details TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_audit_user ON joelfinance.audit_logs (user_id, created_at);

CREATE TABLE joelfinance.application_settings (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES joelfinance.users (id),
    setting_key VARCHAR(80) NOT NULL,
    setting_value TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_setting UNIQUE (user_id, setting_key)
);
