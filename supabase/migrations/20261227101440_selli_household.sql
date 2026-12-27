-- Gemeinsamer Aufgabenkatalog und unveränderliche Erledigungen.
-- Einmal nach der Basismigration (selli_members) anwenden.
create schema if not exists selli_private;
revoke all on schema selli_private from public, anon, authenticated;
grant usage on schema selli_private to authenticated;

-- Nur die eigene Zuordnung aus der geschützten Allowlist, ohne Zugriff auf ihre Adressen.
create function selli_private.household_person()
returns text
language sql stable security definer
set search_path = ''
as $$
  select m.person from public.selli_members m
  where auth.uid() is not null and lower(m.email) = lower(auth.jwt() ->> 'email')
$$;
revoke all on function selli_private.household_person() from public, anon, authenticated;
grant execute on function selli_private.household_person() to authenticated;

create table public.household_tasks (
  id uuid primary key default gen_random_uuid(),
  name text not null check (
    char_length(name) between 1 and 60 and name = btrim(name) and name ~ '[^[:space:]]'
    and name !~ U&'[\000A-\000D\0085\2028\2029]'
  ),
  points integer not null check (points between 1 and 99)
);

create table public.household_entries (
  id uuid primary key default gen_random_uuid(),
  task_id uuid references public.household_tasks(id) on delete set null,
  name text not null,
  points integer not null check (points between 1 and 99),
  person text not null default selli_private.household_person() check (person in ('BASTI', 'MELLI')),
  completed_at timestamptz not null default now()
);
create index household_entries_task on public.household_entries(task_id);
create index household_entries_recent on public.household_entries(completed_at desc, id desc);

alter table public.household_tasks enable row level security;
alter table public.household_entries enable row level security;
revoke all on public.household_tasks, public.household_entries from public, anon, authenticated;
grant select, delete, insert (id, name, points), update (name, points)
  on public.household_tasks to authenticated;
grant select, delete, insert (id, task_id, name, points)
  on public.household_entries to authenticated;

create policy "shared task catalog" on public.household_tasks
  for all to authenticated
  using ((select selli_private.household_person()) is not null)
  with check ((select selli_private.household_person()) is not null);
create policy "members read history" on public.household_entries
  for select to authenticated using ((select selli_private.household_person()) is not null);
-- Auch ein veralteter Client kann nur den gerade gültigen Namen und Wert verbuchen.
create policy "record current task as self" on public.household_entries
  for insert to authenticated with check (
    person = (select selli_private.household_person())
    and exists (
      select 1 from public.household_tasks t
      where t.id = household_entries.task_id and t.name = household_entries.name
        and t.points = household_entries.points
    )
  );
create policy "undo own entries" on public.household_entries
  for delete to authenticated using (person = (select selli_private.household_person()));

insert into public.household_tasks (name, points) values
  ('Abwaschen', 2), ('Wäsche machen', 3), ('Gassi gehen', 2);

-- Ein gemeinsamer Lesestand. Nur die Liste ist begrenzt, nicht die Summen.
create function public.household_snapshot(p_period text)
returns jsonb
language plpgsql stable security invoker
set search_path = ''
as $$
declare
  me text := selli_private.household_person();
  since timestamptz;
  local_now timestamp := now() at time zone 'Europe/Berlin';
begin
  if me is null then
    raise insufficient_privilege using message = 'Household membership required';
  end if;
  case p_period
    when 'WEEK' then since := date_trunc('week', local_now) at time zone 'Europe/Berlin';
    when 'MONTH' then since := date_trunc('month', local_now) at time zone 'Europe/Berlin';
    when 'ALL' then since := '-infinity';
    else raise invalid_parameter_value using message = 'Unknown household period';
  end case;

  return (
    with entries as not materialized (
      select id, name, points, person, completed_at from public.household_entries
      where completed_at >= since and completed_at <= now()
    ), recent as (
      select * from entries order by completed_at desc, id desc limit 30
    )
    select jsonb_build_object(
      'own_person', me,
      'tasks', coalesce((select jsonb_agg(t order by t.name, t.id) from public.household_tasks t), '[]'),
      'recent', coalesce((select jsonb_agg(r order by r.completed_at desc, r.id desc) from recent r), '[]'),
      'basti', jsonb_build_object(
        'count', count(*) filter (where person = 'BASTI'),
        'points', coalesce(sum(points) filter (where person = 'BASTI'), 0)
      ),
      'melli', jsonb_build_object(
        'count', count(*) filter (where person = 'MELLI'),
        'points', coalesce(sum(points) filter (where person = 'MELLI'), 0)
      )
    ) from entries
  );
end
$$;
revoke all on function public.household_snapshot(text) from public, anon, authenticated;
grant execute on function public.household_snapshot(text) to authenticated;
