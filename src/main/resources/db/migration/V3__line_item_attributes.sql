-- Caller attributes on draft lines; they take part in line matching but are not returned. Idempotent: safe to re-run.

ALTER TABLE line_items ADD COLUMN IF NOT EXISTS attributes_json JSONB;
