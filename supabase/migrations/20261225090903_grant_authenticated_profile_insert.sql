-- Table privileges and RLS policies are separate checks.
-- This grant allows signed-in clients to attempt profile creation; the
-- existing "users insert own profile" policy still restricts rows to auth.uid().
grant insert on table public.profiles to authenticated;
