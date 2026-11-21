-- P12 part G. The scheduled clean-up jobs, written from LLD 14 section 1 (question log kept 90 days)
-- and the part C/B rules (7-day windows). Each test runs the job's own command text from cron.job.
-- Run with: supabase test db
begin;
select plan(9);

select is((select count(*)::int from cron.job where jobname in
  ('question-log-purge', 'rtdn-message-purge', 'refresh-token-purge', 'rate-bucket-purge', 'usage-period-rollover')), 5,
  'all five clean-up and roll-over jobs are scheduled');

create function pg_temp.run_job(p_name text) returns void language plpgsql as $f$
begin
  execute (select command from cron.job where jobname = p_name);
end $f$;

-- question log: 90 days is kept, 91 is gone, today is kept
insert into question_log (masked_question, success, logged_on) values
  ('q-today', true, (now() at time zone 'Asia/Kolkata')::date),
  ('q-90',    true, (now() at time zone 'Asia/Kolkata')::date - 90),
  ('q-91',    true, (now() at time zone 'Asia/Kolkata')::date - 91),
  ('q-400',   true, (now() at time zone 'Asia/Kolkata')::date - 400);
select pg_temp.run_job('question-log-purge');
select is((select count(*)::int from question_log where masked_question = 'q-today'), 1, 'question log: today is kept');
select is((select count(*)::int from question_log where masked_question = 'q-90'), 1, 'question log: exactly 90 days old is kept');
select is((select count(*)::int from question_log where masked_question in ('q-91', 'q-400')), 0, 'question log: 91 days and older are deleted');

-- Play notification ids: 7 days is the window for replays
insert into rtdn_message (message_id, seen_at) values
  ('m-new', now() - interval '6 days'), ('m-old', now() - interval '8 days');
select pg_temp.run_job('rtdn-message-purge');
select is((select array_agg(message_id order by message_id) from rtdn_message where message_id in ('m-new', 'm-old')),
          array['m-new'], 'notification ids: 6 days old kept, 8 days old deleted');

-- refresh tokens: removed only a week after they expire
insert into app_user (sid, plan) values ('sid-g', 'free');
insert into refresh_token (sid, family_id, token_hash, expires_at) values
  ('sid-g', gen_random_uuid(), 'rt-live',    now() + interval '30 days'),
  ('sid-g', gen_random_uuid(), 'rt-recent',  now() - interval '6 days'),
  ('sid-g', gen_random_uuid(), 'rt-ancient', now() - interval '8 days');
select pg_temp.run_job('refresh-token-purge');
select is((select array_agg(token_hash order by token_hash) from refresh_token where sid = 'sid-g'),
          array['rt-live', 'rt-recent'], 'refresh tokens: live and just-expired kept, long-expired deleted');

-- rate buckets: an hour of history is enough
insert into rate_bucket (sid, minute, n) values ('sid-g', now() - interval '30 minutes', 1), ('sid-g', now() - interval '3 hours', 1);
select pg_temp.run_job('rate-bucket-purge');
select is((select count(*)::int from rate_bucket where sid = 'sid-g'), 1, 'rate buckets: the last hour is kept, older is deleted');

-- usage period roll-over: running the job twice never fails or duplicates
select pg_temp.run_job('usage-period-rollover');
select lives_ok($$ select pg_temp.run_job('usage-period-rollover') $$, 'usage period roll-over can run twice');
select is((select count(*)::int from usage_period where period = current_usage_period()), 1, 'the current usage period exists exactly once');

select * from finish();
rollback;
