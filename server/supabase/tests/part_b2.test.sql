-- P12 part B (second file): question log and account deletion.
begin;
select plan(10);

select fn_log_question('{"maskedQuestion":"how much on food?","actions":["get_spending"],"workflowId":"w1","replies":["r1","r2"],
                         "success":true,"rephrased":false,"language":"en","appVersion":"2.0.0"}'::jsonb);
select is((select count(*)::int from question_log), 1, 'question logged');
select is((select replies from question_log), '["r1","r2"]'::jsonb, 'replies kept in order');
select is((select logged_on from question_log), (now() at time zone 'Asia/Kolkata')::date, 'date only, no time of day');
select is((select count(*)::int from information_schema.columns
           where table_name = 'question_log' and column_name in ('sid', 'request_id', 'created_at')), 0, 'no sid, no request id, no timestamp');

-- A user with everything, then deleted.
select fn_sign_in('sid-x', 1);
select fn_sign_in('sid-y', 1);
insert into purchase (sid, product_id, token_hash, state) values ('sid-x', 'pro_monthly', 'tok-x', 'active');
insert into "grant" (sid, feature_key, source) values ('sid-x', 'cloud_allowance', 'override');
select fn_count_use('sid-x', 'req-x1', 'cloud_allowance', 'route', 10);
select fn_refresh_issue('sid-x', 'rt-x', gen_random_uuid(), now() + interval '1 day');
select fn_rate_hit('sid-x', 10);
insert into refund_log (sid, product_id) values ('sid-x', 'slm_pack');
select fn_count_use('sid-y', 'req-y1', 'cloud_allowance', 'route', 10);
select ok((select count(*) from audit_log where new_value ->> 'sid' = 'sid-x') > 0, 'the grant insert was audited with the sid');

select fn_account_delete('sid-x');
select is((select count(*)::int from app_user where sid = 'sid-x'), 0, 'app_user removed');
select is((select count(*)::int from purchase where sid = 'sid-x') + (select count(*)::int from "grant" where sid = 'sid-x')
          + (select count(*)::int from usage_event where sid = 'sid-x') + (select count(*)::int from refresh_token where sid = 'sid-x')
          + (select count(*)::int from rate_bucket where sid = 'sid-x'), 0, 'purchases, grants, usage, tokens, rate buckets removed');
select is((select count(*)::int from audit_log where old_value ->> 'sid' = 'sid-x' or new_value ->> 'sid' = 'sid-x'), 0, 'audit rows naming the sid are removed, including those the cascade just wrote');
select is((select count(*)::int from refund_log where sid = 'sid-x'), 1, 'refund_log stays: deleting the account cannot earn a second refund');
select is((select count(*)::int from usage_event where sid = 'sid-y'), 1, 'other users untouched');

select * from finish();
rollback;
