-- dictionary_items now stores both root categories and their child values.
-- category_id remains for compatibility but is no longer required or synced.
DO $$
DECLARE
    constraint_name TEXT;
BEGIN
    FOR constraint_name IN
        SELECT conname
        FROM pg_constraint
        WHERE conrelid = to_regclass('public.dictionary_items')
          AND contype = 'f'
          AND confrelid = to_regclass('public.dictionary_categories')
    LOOP
        EXECUTE format('ALTER TABLE public.dictionary_items DROP CONSTRAINT %I', constraint_name);
    END LOOP;
END $$;

ALTER TABLE public.dictionary_items
    ALTER COLUMN category_id DROP NOT NULL;
