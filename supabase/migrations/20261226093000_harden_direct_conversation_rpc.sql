-- Run the public RPC with caller privileges so its writes obey RLS.
-- Keep only the minimal existing-pair lookup in a non-exposed schema.
create schema if not exists private;
revoke all on schema private from public, anon;
grant usage on schema private to authenticated;

create or replace function private.find_direct_conversation(
  p_user_id uuid,
  p_recipient_user_id uuid
)
returns uuid
language plpgsql
security definer
set search_path = ''
as $function$
declare
  v_conversation_id uuid;
begin
  if auth.uid() is null or auth.uid() <> p_user_id then
    raise exception 'Not authorized to look up this conversation.';
  end if;

  if p_recipient_user_id is null or p_recipient_user_id = p_user_id then
    raise exception 'Choose another account, not your own.';
  end if;

  select c.id
    into v_conversation_id
  from public.conversations c
  join public.conversation_members cm
    on cm.conversation_id = c.id
  where c.is_group = false
  group by c.id
  having count(*) = 2
     and bool_or(cm.user_id = p_user_id)
     and bool_or(cm.user_id = p_recipient_user_id)
  limit 1;

  return v_conversation_id;
end;
$function$;

revoke all on function private.find_direct_conversation(uuid, uuid) from public, anon;
grant execute on function private.find_direct_conversation(uuid, uuid) to authenticated;

create or replace function public.create_direct_conversation(p_recipient_user_id uuid)
returns uuid
language plpgsql
security invoker
set search_path = ''
as $function$
declare
  v_user_id uuid := auth.uid();
  v_conversation_id uuid;
  v_first_user text;
  v_second_user text;
begin
  if v_user_id is null then
    raise exception 'You must be signed in to start a conversation.';
  end if;

  if p_recipient_user_id is null or p_recipient_user_id = v_user_id then
    raise exception 'Choose another account, not your own.';
  end if;

  if v_user_id::text < p_recipient_user_id::text then
    v_first_user := v_user_id::text;
    v_second_user := p_recipient_user_id::text;
  else
    v_first_user := p_recipient_user_id::text;
    v_second_user := v_user_id::text;
  end if;

  perform pg_catalog.pg_advisory_xact_lock(
    pg_catalog.hashtextextended(v_first_user || ':' || v_second_user, 0)
  );

  v_conversation_id := private.find_direct_conversation(v_user_id, p_recipient_user_id);

  if v_conversation_id is not null then
    return v_conversation_id;
  end if;

  insert into public.conversations (created_by, is_group, title)
  values (v_user_id, false, null)
  returning id into v_conversation_id;

  insert into public.conversation_members (conversation_id, user_id)
  values (v_conversation_id, v_user_id), (v_conversation_id, p_recipient_user_id);

  return v_conversation_id;
end;
$function$;

revoke all on function public.create_direct_conversation(uuid) from public, anon;
grant execute on function public.create_direct_conversation(uuid) to authenticated;
