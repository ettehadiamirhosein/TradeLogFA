-- Run against a disposable database with the Supabase schemas and both TradeLogFA migrations.
-- storage.objects rows stand in for completed API uploads. This test rolls the fixtures back.
BEGIN;

INSERT INTO auth.users (id) VALUES
    ('10000000-0000-4000-8000-000000000001'), ('10000000-0000-4000-8000-000000000002');
SET LOCAL ROLE authenticated;

DO $test$
DECLARE
    owner_a UUID := '10000000-0000-4000-8000-000000000001';
    owner_b UUID := '10000000-0000-4000-8000-000000000002';
    image_a UUID := '20000000-0000-4000-8000-000000000001';
    image_b UUID := '20000000-0000-4000-8000-000000000002';
    new_trade JSONB := '{"journal_date_epoch_day":20798,"result_type":"BE"}';
    initial_upload RECORD;
    edit_upload RECORD;
    staged_upload RECORD;
    published RECORD;
    path_a TEXT;
    path_b TEXT;
    staged_path TEXT;
BEGIN
    PERFORM set_config('request.jwt.claim.sub', owner_a::text, true);
    SELECT * INTO initial_upload FROM public.begin_trade_image_upload(NULL, ARRAY[image_a]);
    path_a := owner_a::text || '/' || initial_upload.trade_id::text || '/' || image_a::text;
    path_b := owner_a::text || '/' || initial_upload.trade_id::text || '/' || image_b::text;

    IF EXISTS (SELECT 1 FROM public.completed_trades WHERE id = initial_upload.trade_id) THEN
        RAISE EXCEPTION 'An unfinished trade was visible';
    END IF;
    BEGIN
        PERFORM public.publish_trade_image_upload(initial_upload.upload_id, new_trade, NULL, ARRAY[]::UUID[]);
        RAISE EXCEPTION 'Publish accepted a missing file';
    EXCEPTION WHEN foreign_key_violation THEN NULL;
    END;
    BEGIN
        INSERT INTO storage.objects (bucket_id, name) VALUES ('trade-images', path_b);
        RAISE EXCEPTION 'An unreserved image could be uploaded';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    PERFORM set_config('request.jwt.claim.sub', owner_b::text, true);
    BEGIN
        INSERT INTO storage.objects (bucket_id, name) VALUES ('trade-images', path_a);
        RAISE EXCEPTION 'Another account could upload to the reservation';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    PERFORM set_config('request.jwt.claim.sub', owner_a::text, true);
    INSERT INTO storage.objects (bucket_id, name) VALUES ('trade-images', path_a);
    DELETE FROM storage.objects WHERE bucket_id = 'trade-images' AND name = path_a;
    IF FOUND THEN RAISE EXCEPTION 'A pending image could be deleted'; END IF;

    PERFORM set_config('request.jwt.claim.sub', owner_b::text, true);
    IF EXISTS (SELECT 1 FROM storage.objects WHERE bucket_id = 'trade-images' AND name = path_a) THEN
        RAISE EXCEPTION 'Another account could see the image';
    END IF;
    DELETE FROM storage.objects WHERE bucket_id = 'trade-images' AND name = path_a;
    IF FOUND THEN RAISE EXCEPTION 'Another account could delete the image'; END IF;
    BEGIN
        PERFORM public.publish_trade_image_upload(initial_upload.upload_id, new_trade, NULL, ARRAY[]::UUID[]);
        RAISE EXCEPTION 'Another account could publish the reservation';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    IF public.abort_trade_image_upload(initial_upload.upload_id) THEN
        RAISE EXCEPTION 'Another account could abort the reservation';
    END IF;

    PERFORM set_config('request.jwt.claim.sub', owner_a::text, true);
    SELECT * INTO published FROM public.publish_trade_image_upload(initial_upload.upload_id, new_trade, NULL, ARRAY[]::UUID[]);
    IF published.id <> initial_upload.trade_id OR published.user_id <> owner_a THEN
        RAISE EXCEPTION 'The upload was published under the wrong identity';
    END IF;
    PERFORM public.publish_trade_image_upload(initial_upload.upload_id, new_trade, NULL, ARRAY[]::UUID[]);
    IF (SELECT count(*) FROM public.completed_trades WHERE id = initial_upload.trade_id) <> 1 THEN
        RAISE EXCEPTION 'A publish retry duplicated the trade';
    END IF;
    DELETE FROM storage.objects WHERE bucket_id = 'trade-images' AND name = path_a;
    IF FOUND THEN RAISE EXCEPTION 'A linked image could be deleted'; END IF;
    UPDATE storage.objects SET name = path_b WHERE bucket_id = 'trade-images' AND name = path_a;
    IF FOUND THEN RAISE EXCEPTION 'An existing image path could be overwritten'; END IF;

    SELECT * INTO edit_upload FROM public.begin_trade_image_upload(initial_upload.trade_id, ARRAY[image_b]);
    INSERT INTO storage.objects (bucket_id, name) VALUES ('trade-images', path_b);
    BEGIN
        PERFORM public.publish_trade_image_upload(edit_upload.upload_id, '{"result_type":"BE"}', NULL, ARRAY[]::UUID[]);
        RAISE EXCEPTION 'A stale attachment edit succeeded';
    EXCEPTION WHEN serialization_failure THEN NULL;
    END;
    PERFORM public.publish_trade_image_upload(edit_upload.upload_id, '{"result_type":"BE"}', image_a::text, ARRAY[]::UUID[]);
    IF (SELECT image_ids FROM public.completed_trades WHERE id = initial_upload.trade_id) IS DISTINCT FROM image_b::text THEN
        RAISE EXCEPTION 'The edit did not replace its linked image';
    END IF;
    DELETE FROM storage.objects WHERE bucket_id = 'trade-images' AND name = path_a;
    IF NOT FOUND THEN RAISE EXCEPTION 'The owner could not delete an unlinked image'; END IF;

    SELECT * INTO staged_upload FROM public.begin_trade_image_upload(initial_upload.trade_id, ARRAY[image_a]);
    staged_path := path_a;
    INSERT INTO storage.objects (bucket_id, name) VALUES ('trade-images', staged_path);
    IF NOT public.abort_trade_image_upload(staged_upload.upload_id) THEN
        RAISE EXCEPTION 'The owner could not abort an unfinished upload';
    END IF;
    DELETE FROM storage.objects WHERE bucket_id = 'trade-images' AND name = staged_path;
    IF NOT FOUND THEN RAISE EXCEPTION 'The owner could not clean up an aborted upload'; END IF;

    DELETE FROM public.completed_trades WHERE id = initial_upload.trade_id;
    DELETE FROM storage.objects WHERE bucket_id = 'trade-images' AND name = path_b;
    IF NOT FOUND THEN RAISE EXCEPTION 'The owner could not clean up an image after deleting its trade'; END IF;
END;
$test$;

RESET ROLE;
ROLLBACK;
