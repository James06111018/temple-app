-- Upload parameter settings, merit records and local audit history at sync time.
-- Run this migration on Neon before deploying the matching application build.

CREATE TABLE IF NOT EXISTS merit_categories (
    id BIGINT PRIMARY KEY,
    code TEXT NOT NULL UNIQUE,
    name TEXT NOT NULL,
    is_delete INTEGER NOT NULL DEFAULT 0,
    created_by TEXT NOT NULL DEFAULT 'SYNC',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by TEXT,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS merit_box_openings (
    id BIGINT PRIMARY KEY,
    opening_date DATE NOT NULL,
    serial_no TEXT NOT NULL,
    amount BIGINT NOT NULL CHECK (amount > 0),
    opener TEXT NOT NULL,
    note TEXT NOT NULL DEFAULT '',
    category_code TEXT NOT NULL,
    category_name TEXT NOT NULL,
    created_by TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sync_uuid UUID
);

ALTER TABLE merit_box_openings ADD COLUMN IF NOT EXISTS sync_uuid UUID;
UPDATE merit_box_openings SET sync_uuid = gen_random_uuid() WHERE sync_uuid IS NULL;
ALTER TABLE merit_box_openings ALTER COLUMN sync_uuid SET DEFAULT gen_random_uuid();
CREATE UNIQUE INDEX IF NOT EXISTS uq_merit_box_openings_sync_uuid ON merit_box_openings(sync_uuid);

CREATE TABLE IF NOT EXISTS app_user_audits (
    id BIGINT PRIMARY KEY,
    user_id BIGINT,
    action TEXT NOT NULL,
    changed_by TEXT,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    snapshot TEXT,
    sync_uuid UUID
);
CREATE TABLE IF NOT EXISTS dictionary_audits (
    id BIGINT PRIMARY KEY,
    target_table TEXT NOT NULL,
    target_id BIGINT,
    action TEXT NOT NULL,
    old_value TEXT,
    new_value TEXT,
    changed_by TEXT,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sync_uuid UUID
);
CREATE TABLE IF NOT EXISTS donation_supplement_audits (
    id BIGINT PRIMARY KEY,
    supplement_id BIGINT,
    donation_id BIGINT,
    action TEXT NOT NULL,
    changed_by TEXT,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    snapshot TEXT,
    sync_uuid UUID
);
CREATE TABLE IF NOT EXISTS household_light_audits (
    id BIGINT PRIMARY KEY,
    target_table TEXT NOT NULL,
    target_id BIGINT,
    action TEXT NOT NULL,
    changed_by TEXT,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    note TEXT,
    sync_uuid UUID
);
CREATE TABLE IF NOT EXISTS light_number_audits (
    id BIGINT PRIMARY KEY,
    light_number_id BIGINT,
    action TEXT NOT NULL,
    old_status TEXT,
    new_status TEXT,
    changed_by TEXT,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    detail TEXT,
    sync_uuid UUID
);
CREATE TABLE IF NOT EXISTS merit_category_audits (
    id BIGINT PRIMARY KEY,
    category_id BIGINT,
    action TEXT NOT NULL,
    code TEXT,
    name TEXT,
    changed_by TEXT NOT NULL,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sync_uuid UUID
);
CREATE TABLE IF NOT EXISTS system_settings_audits (
    id BIGINT PRIMARY KEY,
    setting_group TEXT NOT NULL,
    setting_key TEXT NOT NULL,
    old_value TEXT,
    new_value TEXT,
    changed_by TEXT,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sync_uuid UUID
);

ALTER TABLE app_user_audits ADD COLUMN IF NOT EXISTS sync_uuid UUID;
ALTER TABLE dictionary_audits ADD COLUMN IF NOT EXISTS sync_uuid UUID;
ALTER TABLE donation_supplement_audits ADD COLUMN IF NOT EXISTS sync_uuid UUID;
ALTER TABLE household_light_audits ADD COLUMN IF NOT EXISTS sync_uuid UUID;
ALTER TABLE light_number_audits ADD COLUMN IF NOT EXISTS sync_uuid UUID;
ALTER TABLE merit_category_audits ADD COLUMN IF NOT EXISTS sync_uuid UUID;
ALTER TABLE system_settings_audits ADD COLUMN IF NOT EXISTS sync_uuid UUID;

ALTER TABLE app_user_audits ADD COLUMN IF NOT EXISTS user_id BIGINT;
ALTER TABLE app_user_audits ADD COLUMN IF NOT EXISTS action TEXT;
ALTER TABLE app_user_audits ADD COLUMN IF NOT EXISTS changed_by TEXT;
ALTER TABLE app_user_audits ADD COLUMN IF NOT EXISTS changed_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE app_user_audits ADD COLUMN IF NOT EXISTS snapshot TEXT;
ALTER TABLE dictionary_audits ADD COLUMN IF NOT EXISTS target_table TEXT;
ALTER TABLE dictionary_audits ADD COLUMN IF NOT EXISTS target_id BIGINT;
ALTER TABLE dictionary_audits ADD COLUMN IF NOT EXISTS action TEXT;
ALTER TABLE dictionary_audits ADD COLUMN IF NOT EXISTS old_value TEXT;
ALTER TABLE dictionary_audits ADD COLUMN IF NOT EXISTS new_value TEXT;
ALTER TABLE dictionary_audits ADD COLUMN IF NOT EXISTS changed_by TEXT;
ALTER TABLE dictionary_audits ADD COLUMN IF NOT EXISTS changed_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE donation_supplement_audits ADD COLUMN IF NOT EXISTS supplement_id BIGINT;
ALTER TABLE donation_supplement_audits ADD COLUMN IF NOT EXISTS donation_id BIGINT;
ALTER TABLE donation_supplement_audits ADD COLUMN IF NOT EXISTS action TEXT;
ALTER TABLE donation_supplement_audits ADD COLUMN IF NOT EXISTS changed_by TEXT;
ALTER TABLE donation_supplement_audits ADD COLUMN IF NOT EXISTS changed_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE donation_supplement_audits ADD COLUMN IF NOT EXISTS snapshot TEXT;
ALTER TABLE household_light_audits ADD COLUMN IF NOT EXISTS target_table TEXT;
ALTER TABLE household_light_audits ADD COLUMN IF NOT EXISTS target_id BIGINT;
ALTER TABLE household_light_audits ADD COLUMN IF NOT EXISTS action TEXT;
ALTER TABLE household_light_audits ADD COLUMN IF NOT EXISTS changed_by TEXT;
ALTER TABLE household_light_audits ADD COLUMN IF NOT EXISTS changed_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE household_light_audits ADD COLUMN IF NOT EXISTS note TEXT;
ALTER TABLE light_number_audits ADD COLUMN IF NOT EXISTS light_number_id BIGINT;
ALTER TABLE light_number_audits ADD COLUMN IF NOT EXISTS action TEXT;
ALTER TABLE light_number_audits ADD COLUMN IF NOT EXISTS old_status TEXT;
ALTER TABLE light_number_audits ADD COLUMN IF NOT EXISTS new_status TEXT;
ALTER TABLE light_number_audits ADD COLUMN IF NOT EXISTS changed_by TEXT;
ALTER TABLE light_number_audits ADD COLUMN IF NOT EXISTS changed_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE light_number_audits ADD COLUMN IF NOT EXISTS detail TEXT;
ALTER TABLE merit_category_audits ADD COLUMN IF NOT EXISTS category_id BIGINT;
ALTER TABLE merit_category_audits ADD COLUMN IF NOT EXISTS action TEXT;
ALTER TABLE merit_category_audits ADD COLUMN IF NOT EXISTS code TEXT;
ALTER TABLE merit_category_audits ADD COLUMN IF NOT EXISTS name TEXT;
ALTER TABLE merit_category_audits ADD COLUMN IF NOT EXISTS changed_by TEXT;
ALTER TABLE merit_category_audits ADD COLUMN IF NOT EXISTS changed_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE system_settings_audits ADD COLUMN IF NOT EXISTS setting_group TEXT;
ALTER TABLE system_settings_audits ADD COLUMN IF NOT EXISTS setting_key TEXT;
ALTER TABLE system_settings_audits ADD COLUMN IF NOT EXISTS old_value TEXT;
ALTER TABLE system_settings_audits ADD COLUMN IF NOT EXISTS new_value TEXT;
ALTER TABLE system_settings_audits ADD COLUMN IF NOT EXISTS changed_by TEXT;
ALTER TABLE system_settings_audits ADD COLUMN IF NOT EXISTS changed_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP;

UPDATE app_user_audits SET sync_uuid = gen_random_uuid() WHERE sync_uuid IS NULL;
UPDATE dictionary_audits SET sync_uuid = gen_random_uuid() WHERE sync_uuid IS NULL;
UPDATE donation_supplement_audits SET sync_uuid = gen_random_uuid() WHERE sync_uuid IS NULL;
UPDATE household_light_audits SET sync_uuid = gen_random_uuid() WHERE sync_uuid IS NULL;
UPDATE light_number_audits SET sync_uuid = gen_random_uuid() WHERE sync_uuid IS NULL;
UPDATE merit_category_audits SET sync_uuid = gen_random_uuid() WHERE sync_uuid IS NULL;
UPDATE system_settings_audits SET sync_uuid = gen_random_uuid() WHERE sync_uuid IS NULL;

ALTER TABLE app_user_audits ALTER COLUMN sync_uuid SET DEFAULT gen_random_uuid();
ALTER TABLE dictionary_audits ALTER COLUMN sync_uuid SET DEFAULT gen_random_uuid();
ALTER TABLE donation_supplement_audits ALTER COLUMN sync_uuid SET DEFAULT gen_random_uuid();
ALTER TABLE household_light_audits ALTER COLUMN sync_uuid SET DEFAULT gen_random_uuid();
ALTER TABLE light_number_audits ALTER COLUMN sync_uuid SET DEFAULT gen_random_uuid();
ALTER TABLE merit_category_audits ALTER COLUMN sync_uuid SET DEFAULT gen_random_uuid();
ALTER TABLE system_settings_audits ALTER COLUMN sync_uuid SET DEFAULT gen_random_uuid();

CREATE UNIQUE INDEX IF NOT EXISTS uq_app_user_audits_sync_uuid ON app_user_audits(sync_uuid);
CREATE UNIQUE INDEX IF NOT EXISTS uq_dictionary_audits_sync_uuid ON dictionary_audits(sync_uuid);
CREATE UNIQUE INDEX IF NOT EXISTS uq_donation_supplement_audits_sync_uuid ON donation_supplement_audits(sync_uuid);
CREATE UNIQUE INDEX IF NOT EXISTS uq_household_light_audits_sync_uuid ON household_light_audits(sync_uuid);
CREATE UNIQUE INDEX IF NOT EXISTS uq_light_number_audits_sync_uuid ON light_number_audits(sync_uuid);
CREATE UNIQUE INDEX IF NOT EXISTS uq_merit_category_audits_sync_uuid ON merit_category_audits(sync_uuid);
CREATE UNIQUE INDEX IF NOT EXISTS uq_system_settings_audits_sync_uuid ON system_settings_audits(sync_uuid);

-- Ensure cloud-generated ids remain available for newly uploaded rows.
CREATE SEQUENCE IF NOT EXISTS system_settings_sync_id_seq;
ALTER TABLE system_settings ALTER COLUMN id SET DEFAULT nextval('system_settings_sync_id_seq');
ALTER SEQUENCE system_settings_sync_id_seq OWNED BY system_settings.id;
SELECT setval('system_settings_sync_id_seq', COALESCE((SELECT MAX(id) FROM system_settings), 0) + 1, false);

CREATE SEQUENCE IF NOT EXISTS merit_categories_sync_id_seq;
ALTER TABLE merit_categories ALTER COLUMN id SET DEFAULT nextval('merit_categories_sync_id_seq');
ALTER SEQUENCE merit_categories_sync_id_seq OWNED BY merit_categories.id;
SELECT setval('merit_categories_sync_id_seq', COALESCE((SELECT MAX(id) FROM merit_categories), 0) + 1, false);

CREATE SEQUENCE IF NOT EXISTS merit_box_openings_sync_id_seq;
ALTER TABLE merit_box_openings ALTER COLUMN id SET DEFAULT nextval('merit_box_openings_sync_id_seq');
ALTER SEQUENCE merit_box_openings_sync_id_seq OWNED BY merit_box_openings.id;
SELECT setval('merit_box_openings_sync_id_seq', COALESCE((SELECT MAX(id) FROM merit_box_openings), 0) + 1, false);

DO $$
DECLARE
    table_name TEXT;
    sequence_name TEXT;
BEGIN
    FOREACH table_name IN ARRAY ARRAY[
        'app_user_audits', 'dictionary_audits',
        'donation_supplement_audits', 'household_light_audits',
        'light_number_audits', 'merit_category_audits',
        'system_settings_audits'
    ] LOOP
        sequence_name := table_name || '_sync_id_seq';
        EXECUTE format('CREATE SEQUENCE IF NOT EXISTS %I', sequence_name);
        EXECUTE format('ALTER TABLE %I ALTER COLUMN id SET DEFAULT nextval(%L)', table_name, sequence_name);
        EXECUTE format('ALTER SEQUENCE %I OWNED BY %I.id', sequence_name, table_name);
        EXECUTE format(
            'SELECT setval(%L, COALESCE((SELECT MAX(id) FROM %I), 0) + 1, false)',
            sequence_name, table_name
        );
    END LOOP;
END $$;
