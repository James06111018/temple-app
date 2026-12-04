-- Sync donation_audits across multiple desktops (push + pull by sync_uuid).
-- Run this migration on Neon before deploying the matching application build.

CREATE TABLE IF NOT EXISTS donation_audits (
    id BIGINT PRIMARY KEY,
    donation_id BIGINT,
    member_id BIGINT,
    action TEXT NOT NULL,
    changed_by TEXT,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    snapshot TEXT,
    member_name_at_change TEXT,
    before_recorded INTEGER NOT NULL DEFAULT 0,
    before_receipt_no TEXT,
    before_donate_date TEXT,
    before_amount BIGINT,
    before_donate_type TEXT,
    before_creator TEXT,
    after_recorded INTEGER NOT NULL DEFAULT 0,
    after_receipt_no TEXT,
    after_donate_date TEXT,
    after_amount BIGINT,
    after_donate_type TEXT,
    after_creator TEXT,
    reason TEXT,
    supplement_receipt_no TEXT,
    sync_uuid UUID
);

ALTER TABLE donation_audits ADD COLUMN IF NOT EXISTS sync_uuid UUID;
UPDATE donation_audits SET sync_uuid = gen_random_uuid() WHERE sync_uuid IS NULL;
ALTER TABLE donation_audits ALTER COLUMN sync_uuid SET DEFAULT gen_random_uuid();
CREATE UNIQUE INDEX IF NOT EXISTS uq_donation_audits_sync_uuid ON donation_audits(sync_uuid);

CREATE SEQUENCE IF NOT EXISTS donation_audits_sync_id_seq;
ALTER TABLE donation_audits ALTER COLUMN id SET DEFAULT nextval('donation_audits_sync_id_seq');
ALTER SEQUENCE donation_audits_sync_id_seq OWNED BY donation_audits.id;
SELECT setval('donation_audits_sync_id_seq', COALESCE((SELECT MAX(id) FROM donation_audits), 0) + 1, false);
