-- Reference data used by Parameter Settings and Dictionary Settings.
-- Safe to run repeatedly on the Neon database before deploying reference-data sync.

CREATE TABLE IF NOT EXISTS system_settings (
    id BIGINT PRIMARY KEY,
    setting_group TEXT NOT NULL,
    setting_key TEXT NOT NULL,
    setting_value TEXT,
    updated_by TEXT,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (setting_group, setting_key)
);

CREATE TABLE IF NOT EXISTS dictionary_items (
    id BIGSERIAL PRIMARY KEY,
    category_id BIGINT,
    parent_item_id BIGINT,
    code TEXT,
    name TEXT NOT NULL,
    description TEXT,
    amount INTEGER DEFAULT 0,
    direction TEXT DEFAULT '+',
    default_amount INTEGER DEFAULT 0,
    enabled INTEGER NOT NULL DEFAULT 1,
    sort_order INTEGER,
    source_table TEXT,
    source_id INTEGER,
    created_by TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by TEXT,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    item_type TEXT
);

ALTER TABLE dictionary_items ADD COLUMN IF NOT EXISTS item_type TEXT;
CREATE SEQUENCE IF NOT EXISTS dictionary_items_id_seq;
ALTER SEQUENCE dictionary_items_id_seq OWNED BY dictionary_items.id;
ALTER TABLE dictionary_items ALTER COLUMN id SET DEFAULT nextval('dictionary_items_id_seq');
SELECT setval(
    'dictionary_items_id_seq',
    COALESCE((SELECT MAX(id) FROM dictionary_items), 1),
    EXISTS (SELECT 1 FROM dictionary_items)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_dictionary_items_type_parent_code
    ON dictionary_items(item_type, COALESCE(parent_item_id, 0::BIGINT), code)
    WHERE code IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_dictionary_items_parent ON dictionary_items(parent_item_id);
CREATE INDEX IF NOT EXISTS idx_dictionary_items_updated_at ON dictionary_items(updated_at);
CREATE INDEX IF NOT EXISTS idx_system_settings_updated_at ON system_settings(updated_at);
