-- Supabase baseline for the TradeLogDatabase v2 Room schema (UTF-8 database).
BEGIN;

CREATE TABLE public.completed_trades (
    id BIGINT GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME public.completed_trades_id_seq CACHE 1),
    user_id UUID NOT NULL DEFAULT auth.uid() REFERENCES auth.users (id) ON DELETE CASCADE,
    journal_date_epoch_day BIGINT NOT NULL,
    result_type TEXT NOT NULL,
    result_level INTEGER,
    symbol TEXT,
    direction TEXT,
    timeframe_minutes INTEGER,
    session TEXT,
    setups TEXT,
    market_conditions TEXT,
    entry_reason TEXT,
    mistakes TEXT,
    strengths TEXT,
    lesson TEXT,
    description TEXT,
    image_ids TEXT,

    -- Room IDs are unique within a journal, not across accounts.
    PRIMARY KEY (user_id, id),
    CONSTRAINT completed_trades_id_check CHECK (id > 0),
    -- Inclusive java.time.LocalDate.MIN and LocalDate.MAX epoch days.
    CONSTRAINT completed_trades_journal_date_check CHECK (
        journal_date_epoch_day BETWEEN -365243219162 AND 365241780471
    ),
    CONSTRAINT completed_trades_result_check CHECK (
        (result_type IN ('TP', 'SL') AND result_level IS NOT NULL AND result_level > 0)
        OR (result_type IN ('BE', 'MC') AND result_level IS NULL)
    ),
    CONSTRAINT completed_trades_direction_check CHECK (direction IN ('BUY', 'SELL')),
    CONSTRAINT completed_trades_timeframe_check CHECK (timeframe_minutes > 0),
    CONSTRAINT completed_trades_session_check CHECK (session IN ('ASIA', 'LONDON', 'NEW_YORK', 'OTHER')),

    -- Use Kotlin/JVM's whitespace set and count supplementary characters as two UTF-16 units.
    CONSTRAINT completed_trades_symbol_check CHECK (
        symbol IS NULL OR (
            symbol COLLATE "C" ~ U&'[^\0009-\000D\001C-\0020\00A0\1680\2000-\200A\2028\2029\202F\205F\3000]'
            AND char_length(regexp_replace(symbol COLLATE "C", U&'[\+010000-\+10FFFF]', 'xx', 'g')) <= 128
        )
    ),
    CONSTRAINT completed_trades_notes_length_check CHECK (
        GREATEST(
            char_length(regexp_replace(market_conditions COLLATE "C", U&'[\+010000-\+10FFFF]', 'xx', 'g')),
            char_length(regexp_replace(entry_reason COLLATE "C", U&'[\+010000-\+10FFFF]', 'xx', 'g')),
            char_length(regexp_replace(mistakes COLLATE "C", U&'[\+010000-\+10FFFF]', 'xx', 'g')),
            char_length(regexp_replace(strengths COLLATE "C", U&'[\+010000-\+10FFFF]', 'xx', 'g')),
            char_length(regexp_replace(lesson COLLATE "C", U&'[\+010000-\+10FFFF]', 'xx', 'g')),
            char_length(regexp_replace(description COLLATE "C", U&'[\+010000-\+10FFFF]', 'xx', 'g'))
        ) <= 16384
    ),

    -- Room uses NULL for empty lists and comma-delimited text for populated lists.
    CONSTRAINT completed_trades_setups_check CHECK (
        setups IS NULL OR (
            cardinality(string_to_array(setups, ',')) BETWEEN 1 AND 8
            AND string_to_array(setups COLLATE "C", ',') <@ ARRAY[
                'BREAKEVEN', 'MTR', 'ORIGIN_BREAKOUT', 'ORIGIN_REVERSAL',
                'DAY_RANGE_BREAKOUT', 'DAY_RANGE_REVERSAL',
                'PREVIOUS_DAY_RANGE_BREAKOUT', 'PREVIOUS_DAY_RANGE_REVERSAL'
            ]::TEXT[]
            AND setups COLLATE "C" !~ $duplicates$(^|,)([^,]+)(,[^,]+)*,\2(,|$)$duplicates$
        )
    ),
    CONSTRAINT completed_trades_image_ids_check CHECK (
        image_ids IS NULL OR (
            cardinality(string_to_array(image_ids, ',')) BETWEEN 1 AND 5
            -- The UUID round trip checks canonical spelling without changing the stored list or its order.
            AND image_ids COLLATE "C" = array_to_string(string_to_array(image_ids, ',')::UUID[], ',')
            AND image_ids COLLATE "C" !~ $duplicates$(^|,)([^,]+)(,[^,]+)*,\2(,|$)$duplicates$
        )
    )
);

CREATE INDEX index_completed_trades_user_date
    ON public.completed_trades (user_id, journal_date_epoch_day, id);

ALTER TABLE public.completed_trades ENABLE ROW LEVEL SECURITY;

REVOKE ALL ON TABLE public.completed_trades FROM PUBLIC, anon, authenticated, service_role;
REVOKE ALL ON SEQUENCE public.completed_trades_id_seq FROM PUBLIC, anon, authenticated, service_role;

GRANT SELECT, DELETE ON TABLE public.completed_trades TO authenticated;
GRANT SELECT ON TABLE public.completed_trades TO service_role;
GRANT INSERT (
    journal_date_epoch_day, result_type, result_level, symbol, direction, timeframe_minutes,
    session, setups, market_conditions, entry_reason, mistakes, strengths, lesson, description, image_ids
) ON TABLE public.completed_trades TO authenticated;
-- The journal editor preserves the saved trade's ID and date.
GRANT UPDATE (
    result_type, result_level, symbol, direction, timeframe_minutes, session, setups,
    market_conditions, entry_reason, mistakes, strengths, lesson, description, image_ids
) ON TABLE public.completed_trades TO authenticated;

CREATE POLICY completed_trades_read_own ON public.completed_trades
    FOR SELECT TO authenticated USING (user_id = (SELECT auth.uid()));
CREATE POLICY completed_trades_insert_own ON public.completed_trades
    FOR INSERT TO authenticated WITH CHECK (user_id = (SELECT auth.uid()));
CREATE POLICY completed_trades_update_own ON public.completed_trades
    FOR UPDATE TO authenticated
    USING (user_id = (SELECT auth.uid())) WITH CHECK (user_id = (SELECT auth.uid()));
CREATE POLICY completed_trades_delete_own ON public.completed_trades
    FOR DELETE TO authenticated USING (user_id = (SELECT auth.uid()));

CREATE SCHEMA tradelog_private;
REVOKE ALL ON SCHEMA tradelog_private FROM PUBLIC, anon, authenticated, service_role;

-- A receipt binds one source journal to one destination and makes exact retries safe.
CREATE TABLE tradelog_private.legacy_journal_imports (
    user_id UUID PRIMARY KEY REFERENCES auth.users (id) ON DELETE CASCADE,
    source_id UUID NOT NULL UNIQUE,
    legacy_sequence BIGINT NOT NULL CHECK (legacy_sequence >= 0),
    snapshot_sha256 BYTEA NOT NULL CHECK (octet_length(snapshot_sha256) = 32),
    trade_count BIGINT NOT NULL CHECK (trade_count >= 0)
);

ALTER TABLE tradelog_private.legacy_journal_imports ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON TABLE tradelog_private.legacy_journal_imports FROM PUBLIC, anon, authenticated, service_role;

-- Object key: <user UUID>/<original trade ID>/<original image UUID>.
-- The Storage API manages object bytes; image_ids remains the ordered reference list.
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES ('trade-images', 'trade-images', false, 20971520, ARRAY['image/*']);

-- Restrictive guards also apply if another Storage policy grants wider access.
CREATE POLICY trade_images_block_anonymous ON storage.objects AS RESTRICTIVE
    FOR ALL TO anon
    USING (bucket_id IS DISTINCT FROM 'trade-images');

-- FOR ALL reuses USING as WITH CHECK, including for uploads.
CREATE POLICY trade_images_require_owned_trade ON storage.objects AS RESTRICTIVE
    FOR ALL TO authenticated
    USING (
        bucket_id IS DISTINCT FROM 'trade-images'
        OR EXISTS (
            SELECT 1
            FROM public.completed_trades AS trade
            WHERE trade.user_id = (SELECT auth.uid())
                AND storage.objects.name = trade.user_id::TEXT || '/' || trade.id::TEXT
                    || '/' || split_part(storage.objects.name, '/', 3)
                AND split_part(storage.objects.name, '/', 3) = ANY (string_to_array(trade.image_ids, ','))
        )
    );

CREATE POLICY trade_images_read_own ON storage.objects
    FOR SELECT TO authenticated USING (bucket_id = 'trade-images');
CREATE POLICY trade_images_upload_own ON storage.objects
    FOR INSERT TO authenticated WITH CHECK (bucket_id = 'trade-images');
CREATE POLICY trade_images_block_overwrite ON storage.objects AS RESTRICTIVE
    FOR UPDATE TO authenticated
    USING (bucket_id IS DISTINCT FROM 'trade-images')
    WITH CHECK (bucket_id IS DISTINCT FROM 'trade-images');
CREATE POLICY trade_images_block_client_delete ON storage.objects AS RESTRICTIVE
    FOR DELETE TO authenticated
    USING (bucket_id IS DISTINCT FROM 'trade-images');

-- Only a trusted backend may call this RPC. It must verify the destination session and source
-- authorization, and upload and verify the images through the Storage API before committing.
-- Capture rows (in Room ID order) and sqlite_sequence together in the device's Room snapshot.
-- The function receives the verified user UUID separately; legacy rows must not carry one.
CREATE FUNCTION public.import_legacy_journal(
    p_user_id UUID,
    p_source_id UUID,
    p_legacy_sequence BIGINT,
    p_trades JSONB
) RETURNS BIGINT
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $import$
DECLARE
    v_receipt tradelog_private.legacy_journal_imports%ROWTYPE;
    v_snapshot_sha256 BYTEA;
    v_trade_count BIGINT;
    v_sequence_last BIGINT;
    v_sequence_called BOOLEAN;
    v_sequence_high_water BIGINT;
    v_required_high_water BIGINT;
BEGIN
    -- The emptiness check must see writes committed while acquiring the table lock.
    IF current_setting('transaction_isolation') <> 'read committed' THEN
        RAISE EXCEPTION 'Legacy import requires READ COMMITTED isolation' USING ERRCODE = '25000';
    END IF;

    IF p_user_id IS NULL OR p_source_id IS NULL OR p_legacy_sequence IS NULL
        OR p_legacy_sequence < 0 OR jsonb_typeof(p_trades) IS DISTINCT FROM 'array' THEN
        RAISE EXCEPTION 'A user, source, nonnegative legacy sequence, and trade array are required'
            USING ERRCODE = '22023';
    END IF;

    IF EXISTS (
        SELECT 1 FROM jsonb_array_elements(p_trades) AS incoming(trade)
        WHERE jsonb_typeof(incoming.trade) <> 'object' OR incoming.trade ? 'user_id'
    ) THEN
        RAISE EXCEPTION 'Legacy trades must be objects without user_id' USING ERRCODE = '22023';
    END IF;

    v_snapshot_sha256 := sha256(convert_to(p_trades::TEXT, 'UTF8'));

    -- Serialize imports and normal trade writes only for the database portion of the import.
    LOCK TABLE public.completed_trades IN SHARE ROW EXCLUSIVE MODE;

    SELECT receipt.* INTO v_receipt
    FROM tradelog_private.legacy_journal_imports AS receipt
    WHERE receipt.user_id = p_user_id;

    IF FOUND THEN
        IF v_receipt.source_id = p_source_id AND v_receipt.legacy_sequence = p_legacy_sequence
            AND v_receipt.snapshot_sha256 = v_snapshot_sha256 THEN
            RETURN v_receipt.trade_count;
        END IF;
        RAISE EXCEPTION 'A different snapshot was already imported for this user' USING ERRCODE = '23505';
    END IF;

    IF EXISTS (SELECT 1 FROM tradelog_private.legacy_journal_imports WHERE source_id = p_source_id)
        OR EXISTS (SELECT 1 FROM public.completed_trades WHERE user_id = p_user_id) THEN
        RAISE EXCEPTION 'Legacy import requires an unused source and an empty destination journal'
            USING ERRCODE = '23505';
    END IF;

    INSERT INTO public.completed_trades (
        user_id, id, journal_date_epoch_day, result_type, result_level, symbol, direction,
        timeframe_minutes, session, setups, market_conditions, entry_reason, mistakes,
        strengths, lesson, description, image_ids
    ) OVERRIDING SYSTEM VALUE
    SELECT p_user_id, source.id, source.journal_date_epoch_day, source.result_type, source.result_level,
        source.symbol, source.direction, source.timeframe_minutes, source.session, source.setups,
        source.market_conditions, source.entry_reason, source.mistakes, source.strengths,
        source.lesson, source.description, source.image_ids
    FROM jsonb_populate_recordset(NULL::public.completed_trades, p_trades) AS source;
    GET DIAGNOSTICS v_trade_count = ROW_COUNT;

    IF EXISTS (
        SELECT 1 FROM public.completed_trades
        WHERE user_id = p_user_id AND id > p_legacy_sequence
    ) THEN
        RAISE EXCEPTION 'The legacy sequence is below an imported trade ID' USING ERRCODE = '22023';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM public.completed_trades AS trade
        CROSS JOIN LATERAL unnest(string_to_array(trade.image_ids, ',')) AS image(image_id)
        WHERE trade.user_id = p_user_id AND NOT EXISTS (
            SELECT 1 FROM storage.objects AS object
            WHERE object.bucket_id = 'trade-images'
                AND object.name = trade.user_id::TEXT || '/' || trade.id::TEXT || '/' || image.image_id
        )
    ) THEN
        RAISE EXCEPTION 'An imported trade references a missing Storage object' USING ERRCODE = '23503';
    END IF;

    SELECT last_value, is_called INTO v_sequence_last, v_sequence_called
    FROM public.completed_trades_id_seq;

    -- A fresh or restarted sequence has not yet returned last_value when is_called is false.
    v_sequence_high_water := CASE WHEN v_sequence_called THEN v_sequence_last ELSE v_sequence_last - 1 END;
    v_required_high_water := GREATEST(
        p_legacy_sequence, v_sequence_high_water, (SELECT max(id) FROM public.completed_trades)
    );
    IF v_required_high_water = 9223372036854775807 THEN
        RAISE EXCEPTION 'The trade identity sequence has no remaining values' USING ERRCODE = '22003';
    END IF;
    IF v_required_high_water > v_sequence_high_water THEN
        -- RESTART is transactional; failed imports cannot advance or rewind the sequence.
        EXECUTE format('ALTER SEQUENCE public.completed_trades_id_seq RESTART WITH %s', v_required_high_water + 1);
    END IF;

    INSERT INTO tradelog_private.legacy_journal_imports (
        user_id, source_id, legacy_sequence, snapshot_sha256, trade_count
    ) VALUES (p_user_id, p_source_id, p_legacy_sequence, v_snapshot_sha256, v_trade_count);

    RETURN v_trade_count;
END;
$import$;

REVOKE ALL ON FUNCTION public.import_legacy_journal(UUID, UUID, BIGINT, JSONB) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.import_legacy_journal(UUID, UUID, BIGINT, JSONB) TO service_role;

COMMIT;
