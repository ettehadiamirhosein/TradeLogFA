BEGIN;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM storage.buckets WHERE id = 'trade-images' AND public IS FALSE)
        OR NOT EXISTS (
            SELECT 1 FROM pg_catalog.pg_class WHERE oid = 'storage.objects'::regclass AND relrowsecurity
        ) THEN
        RAISE EXCEPTION 'The private trade-images bucket and Storage RLS are required';
    END IF;
END;
$$;

-- Reserve paths before uploading. A new trade is not visible until every image is uploaded.
CREATE TABLE tradelog_private.trade_image_uploads (
    upload_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users (id) ON DELETE CASCADE,
    trade_id BIGINT NOT NULL CHECK (trade_id > 0),
    new_trade BOOLEAN NOT NULL,
    image_ids UUID[] NOT NULL CHECK (cardinality(image_ids) BETWEEN 1 AND 5),
    expires_at TIMESTAMPTZ NOT NULL DEFAULT (now() + interval '1 hour'),
    published BOOLEAN NOT NULL DEFAULT false
);
CREATE INDEX trade_image_uploads_pending_owner ON tradelog_private.trade_image_uploads (user_id)
    WHERE NOT published;
ALTER TABLE tradelog_private.trade_image_uploads ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON TABLE tradelog_private.trade_image_uploads FROM PUBLIC, anon, authenticated, service_role;

CREATE FUNCTION public.begin_trade_image_upload(p_trade_id BIGINT, p_image_ids UUID[])
RETURNS TABLE (upload_id UUID, trade_id BIGINT)
LANGUAGE plpgsql
SECURITY DEFINER SET search_path = ''
AS $$
DECLARE
    v_owner UUID := auth.uid();
    v_trade_id BIGINT := p_trade_id;
    v_upload_id UUID;
BEGIN
    IF v_owner IS NULL THEN
        RAISE EXCEPTION 'Sign in to upload trade images' USING ERRCODE = '42501';
    END IF;
    IF p_image_ids IS NULL OR cardinality(p_image_ids) NOT BETWEEN 1 AND 5
        OR cardinality(p_image_ids) <> (SELECT count(DISTINCT img) FROM unnest(p_image_ids) AS i(img)) THEN
        RAISE EXCEPTION 'Upload requires one to five distinct image IDs' USING ERRCODE = '22023';
    END IF;

    IF v_trade_id IS NULL THEN
        -- Coordinate allocation with the legacy import, which can restart the identity sequence.
        LOCK TABLE public.completed_trades IN ROW EXCLUSIVE MODE;
        v_trade_id := nextval('public.completed_trades_id_seq'::regclass);
    ELSIF NOT EXISTS (SELECT 1 FROM public.completed_trades t WHERE t.user_id = v_owner AND t.id = v_trade_id) THEN
        RAISE EXCEPTION 'Trade not found' USING ERRCODE = '42501';
    END IF;

    INSERT INTO tradelog_private.trade_image_uploads AS upload (user_id, trade_id, new_trade, image_ids)
    VALUES (v_owner, v_trade_id, p_trade_id IS NULL, p_image_ids)
    RETURNING upload.upload_id INTO v_upload_id;
    RETURN QUERY SELECT v_upload_id, v_trade_id;
END;
$$;

CREATE FUNCTION public.publish_trade_image_upload(
    p_upload_id UUID, p_trade JSONB, p_expected_image_ids TEXT, p_retained_image_ids UUID[]
) RETURNS TABLE (id BIGINT, user_id UUID)
LANGUAGE plpgsql
SECURITY DEFINER SET search_path = ''
AS $$
DECLARE
    v_owner UUID := auth.uid();
    v_upload tradelog_private.trade_image_uploads%ROWTYPE;
    v_values public.completed_trades%ROWTYPE;
    v_current_images TEXT;
    v_new_images TEXT;
BEGIN
    SELECT upload.* INTO v_upload FROM tradelog_private.trade_image_uploads AS upload
    WHERE upload.upload_id = p_upload_id AND upload.user_id = v_owner
    FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Upload reservation not found' USING ERRCODE = '42501';
    END IF;
    IF v_upload.published THEN
        -- A retry after a lost response must not insert a second trade or reapply an edit.
        RETURN QUERY SELECT v_upload.trade_id, v_owner;
        RETURN;
    END IF;
    IF v_upload.expires_at <= now() THEN
        RAISE EXCEPTION 'Upload reservation expired' USING ERRCODE = '22023';
    END IF;
    IF jsonb_typeof(p_trade) IS DISTINCT FROM 'object' OR p_trade ?| ARRAY['id', 'user_id', 'image_ids']
        OR p_retained_image_ids IS NULL OR array_position(p_retained_image_ids, NULL) IS NOT NULL THEN
        RAISE EXCEPTION 'Invalid trade upload payload' USING ERRCODE = '22023';
    END IF;
    IF EXISTS (
        SELECT 1 FROM unnest(v_upload.image_ids) AS i(img)
        WHERE NOT EXISTS (
            SELECT 1 FROM storage.objects AS object WHERE object.bucket_id = 'trade-images'
                AND object.name = v_owner::text || '/' || v_upload.trade_id::text || '/' || i.img::text
        )
    ) THEN
        RAISE EXCEPTION 'A reserved image has not been uploaded' USING ERRCODE = '23503';
    END IF;

    SELECT * INTO v_values FROM jsonb_populate_record(NULL::public.completed_trades, p_trade);
    v_new_images := array_to_string(p_retained_image_ids || v_upload.image_ids, ',');
    IF v_upload.new_trade THEN
        IF cardinality(p_retained_image_ids) <> 0 OR p_expected_image_ids IS NOT NULL THEN
            RAISE EXCEPTION 'New trades cannot reuse saved images' USING ERRCODE = '22023';
        END IF;
        INSERT INTO public.completed_trades (
            id, user_id, journal_date_epoch_day, result_type, result_level, symbol, direction,
            timeframe_minutes, session, setups, market_conditions, entry_reason, mistakes,
            strengths, lesson, description, image_ids
        ) OVERRIDING SYSTEM VALUE VALUES (
            v_upload.trade_id, v_owner, v_values.journal_date_epoch_day, v_values.result_type,
            v_values.result_level, v_values.symbol, v_values.direction, v_values.timeframe_minutes,
            v_values.session, v_values.setups, v_values.market_conditions, v_values.entry_reason,
            v_values.mistakes, v_values.strengths, v_values.lesson, v_values.description, v_new_images
        );
    ELSE
        SELECT trade.image_ids INTO v_current_images FROM public.completed_trades AS trade
        WHERE trade.id = v_upload.trade_id AND trade.user_id = v_owner
        FOR UPDATE;
        IF NOT FOUND OR v_current_images IS DISTINCT FROM p_expected_image_ids THEN
            RAISE EXCEPTION 'Trade images changed; reload the trade' USING ERRCODE = '40001';
        END IF;
        IF p_trade ? 'journal_date_epoch_day' OR EXISTS (
            SELECT 1 FROM unnest(p_retained_image_ids) AS i(img)
            WHERE NOT (i.img::text = ANY(coalesce(string_to_array(v_current_images, ','), ARRAY[]::text[])))
        ) THEN
            RAISE EXCEPTION 'Invalid edit to a saved trade' USING ERRCODE = '22023';
        END IF;
        UPDATE public.completed_trades AS trade SET
            result_type = v_values.result_type, result_level = v_values.result_level,
            symbol = v_values.symbol, direction = v_values.direction, timeframe_minutes = v_values.timeframe_minutes,
            session = v_values.session, setups = v_values.setups, market_conditions = v_values.market_conditions,
            entry_reason = v_values.entry_reason, mistakes = v_values.mistakes, strengths = v_values.strengths,
            lesson = v_values.lesson, description = v_values.description, image_ids = v_new_images
        WHERE trade.id = v_upload.trade_id AND trade.user_id = v_owner;
    END IF;

    UPDATE tradelog_private.trade_image_uploads AS upload SET published = true
    WHERE upload.upload_id = p_upload_id AND upload.user_id = v_owner;
    RETURN QUERY SELECT v_upload.trade_id, v_owner;
END;
$$;

CREATE FUNCTION public.abort_trade_image_upload(p_upload_id UUID) RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER SET search_path = ''
AS $$
BEGIN
    DELETE FROM tradelog_private.trade_image_uploads AS upload
    WHERE upload.upload_id = p_upload_id AND upload.user_id = auth.uid() AND NOT upload.published;
    RETURN FOUND;
END;
$$;

REVOKE ALL ON FUNCTION public.begin_trade_image_upload(BIGINT, UUID[]),
    public.publish_trade_image_upload(UUID, JSONB, TEXT, UUID[]), public.abort_trade_image_upload(UUID)
    FROM PUBLIC, anon, authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.begin_trade_image_upload(BIGINT, UUID[]),
    public.publish_trade_image_upload(UUID, JSONB, TEXT, UUID[]), public.abort_trade_image_upload(UUID)
    TO authenticated;

CREATE FUNCTION tradelog_private.has_pending_trade_image(p_name TEXT, p_require_unexpired BOOLEAN)
RETURNS BOOLEAN LANGUAGE sql STABLE
SECURITY DEFINER SET search_path = ''
AS $$
    SELECT EXISTS (
        SELECT 1 FROM tradelog_private.trade_image_uploads AS upload
        CROSS JOIN LATERAL unnest(upload.image_ids) AS i(img)
        WHERE upload.user_id = auth.uid() AND NOT upload.published
            AND (NOT p_require_unexpired OR upload.expires_at > now())
            AND p_name = upload.user_id::text || '/' || upload.trade_id::text || '/' || i.img::text
    );
$$;
REVOKE ALL ON FUNCTION tradelog_private.has_pending_trade_image(TEXT, BOOLEAN) FROM PUBLIC, anon, authenticated, service_role;
GRANT USAGE ON SCHEMA tradelog_private TO authenticated;
GRANT EXECUTE ON FUNCTION tradelog_private.has_pending_trade_image(TEXT, BOOLEAN) TO authenticated;

DROP POLICY IF EXISTS trade_images_require_owned_trade ON storage.objects;
DROP POLICY IF EXISTS trade_images_block_client_delete ON storage.objects;

-- Keep the baseline anonymous-access and overwrite blocks. SELECT on one's own paths also
-- lets the Storage API find files for deletion after the trade has removed the references.
CREATE POLICY trade_images_scope_owner ON storage.objects AS RESTRICTIVE
    FOR ALL TO authenticated USING (
        bucket_id IS DISTINCT FROM 'trade-images' OR (
            split_part(name, '/', 1) = (SELECT auth.uid())::text
            AND name ~ '^[^/]+/[1-9][0-9]{0,18}/[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$'
        )
    );

CREATE POLICY trade_images_require_reservation ON storage.objects AS RESTRICTIVE
    FOR INSERT TO authenticated WITH CHECK (
        bucket_id IS DISTINCT FROM 'trade-images' OR tradelog_private.has_pending_trade_image(name, true)
    );

CREATE POLICY trade_images_delete_own ON storage.objects
    FOR DELETE TO authenticated USING (bucket_id = 'trade-images');

CREATE POLICY trade_images_delete_only_unlinked ON storage.objects AS RESTRICTIVE
    FOR DELETE TO authenticated USING (
        bucket_id IS DISTINCT FROM 'trade-images' OR (
            -- Keep pending objects until the reservation is aborted or published. Expiry alone
            -- must not race deletion against a publish transaction that already holds the reservation.
            NOT tradelog_private.has_pending_trade_image(name, false)
            AND NOT EXISTS (
                SELECT 1 FROM public.completed_trades AS trade
                WHERE trade.user_id = (SELECT auth.uid())
                    AND storage.objects.name = trade.user_id::text || '/' || trade.id::text
                        || '/' || split_part(storage.objects.name, '/', 3)
                    AND split_part(storage.objects.name, '/', 3) = ANY(string_to_array(trade.image_ids, ','))
            )
        )
    );

COMMIT;
