-- ============================================================================
-- LexIA Legal Assistant — Esquema Supabase + Seguridad RLS para Panel Admin
-- Ejecutar completo una sola vez en: Supabase Dashboard > SQL Editor > New Query
-- ============================================================================

-- 1. Tabla de usuarios registrados en la app Android
create table if not exists public.app_users (
    id text primary key,
    email text unique not null,
    display_name text not null default '',
    auth_provider text not null default 'GOOGLE',
    license_tier text not null default 'PROFESIONAL_FAISS',
    role text not null default 'user' check (role in ('user', 'admin')),
    cedula text default '',
    is_active boolean not null default true,
    total_queries integer not null default 0,
    created_at timestamptz not null default now(),
    last_seen_at timestamptz not null default now()
);

-- 2. Tabla de consultas y eventos de comportamiento de la app
create table if not exists public.app_consultations (
    id bigserial primary key,
    user_id text not null,
    user_email text default '',
    event_type text not null default 'chat_query', -- chat_query | search_local | search_ai | explain_article | print
    law_id text not null default 'cpeum',
    article_id text default '',
    query_text text default '',
    search_mode text not null default 'LOCAL',     -- LOCAL | AI | ARTICLE | AI_OPINION | BOTH
    ai_model text default '',
    is_voice boolean not null default false,
    created_at timestamptz not null default now()
);

create index if not exists idx_app_consultations_created_at on public.app_consultations (created_at desc);
create index if not exists idx_app_consultations_user_id on public.app_consultations (user_id);
create index if not exists idx_app_consultations_law_id on public.app_consultations (law_id);
create index if not exists idx_app_consultations_event_type on public.app_consultations (event_type);

-- 3. Registrar al usuario administrador inicial
insert into public.app_users (id, email, display_name, auth_provider, license_tier, role, is_active)
values (
    'admin_rafael',
    'rafael.riot.o@gmail.com',
    'Rafael Oropeza (Administrador)',
    'CREDENTIALS',
    'PODER_JUDICIAL',
    'admin',
    true
)
on conflict (email) do update
set role = 'admin',
    is_active = true,
    license_tier = 'PODER_JUDICIAL';

-- 4. Función de verificación de administrador (validada en servidor por JWT de Supabase Auth)
create or replace function public.is_lexia_admin()
returns boolean
language sql
stable
security definer
set search_path = public
as $$
    select
        lower(coalesce(auth.jwt() ->> 'email', '')) = 'rafael.riot.o@gmail.com'
        or exists (
            select 1
            from public.app_users u
            where lower(u.email) = lower(coalesce(auth.jwt() ->> 'email', ''))
              and u.role = 'admin'
              and u.is_active = true
        );
$$;

-- 5. Activar Row Level Security (RLS) estricto
alter table public.app_users enable row level security;
alter table public.app_consultations enable row level security;

-- Solo el administrador autenticado puede leer, modificar o eliminar registros
drop policy if exists "admin_read_users" on public.app_users;
create policy "admin_read_users"
    on public.app_users for select
    to authenticated
    using (public.is_lexia_admin());

drop policy if exists "admin_update_users" on public.app_users;
create policy "admin_update_users"
    on public.app_users for update
    to authenticated
    using (public.is_lexia_admin())
    with check (public.is_lexia_admin());

drop policy if exists "admin_delete_users" on public.app_users;
create policy "admin_delete_users"
    on public.app_users for delete
    to authenticated
    using (public.is_lexia_admin());

drop policy if exists "admin_read_consultations" on public.app_consultations;
create policy "admin_read_consultations"
    on public.app_consultations for select
    to authenticated
    using (public.is_lexia_admin());

drop policy if exists "admin_delete_consultations" on public.app_consultations;
create policy "admin_delete_consultations"
    on public.app_consultations for delete
    to authenticated
    using (public.is_lexia_admin());

-- 6. RPC seguras (SECURITY DEFINER) para que la app Android registre inicios de sesión y consultas
--    sin conceder permisos SELECT al cliente anónimo.
create or replace function public.record_user_signin(
    p_id text,
    p_email text,
    p_display_name text,
    p_auth_provider text,
    p_license_tier text,
    p_role text default 'user',
    p_cedula text default ''
)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
    v_email text := lower(trim(coalesce(p_email, '')));
    v_safe_role text := case when v_email = 'rafael.riot.o@gmail.com' then 'admin' else 'user' end;
begin
    if v_email = '' then
        return;
    end if;

    insert into public.app_users (
        id, email, display_name, auth_provider, license_tier, role, cedula, last_seen_at
    )
    values (
        coalesce(nullif(trim(p_id), ''), 'usr_' || substr(md5(v_email), 1, 16)),
        v_email,
        coalesce(p_display_name, ''),
        coalesce(nullif(p_auth_provider, ''), 'GOOGLE'),
        coalesce(nullif(p_license_tier, ''), 'PROFESIONAL_FAISS'),
        v_safe_role,
        coalesce(p_cedula, ''),
        now()
    )
    on conflict (email) do update
    set display_name = case when excluded.display_name <> '' then excluded.display_name else app_users.display_name end,
        auth_provider = excluded.auth_provider,
        cedula = case when excluded.cedula <> '' then excluded.cedula else app_users.cedula end,
        last_seen_at = now();
end;
$$;

create or replace function public.record_consultation_event(
    p_user_id text,
    p_event_type text,
    p_law_id text,
    p_article_id text default '',
    p_query_text text default '',
    p_search_mode text default 'LOCAL',
    p_ai_model text default '',
    p_is_voice boolean default false
)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
    v_email text;
begin
    select email into v_email from public.app_users where id = p_user_id limit 1;

    insert into public.app_consultations (
        user_id, user_email, event_type, law_id, article_id, query_text, search_mode, ai_model, is_voice
    )
    values (
        coalesce(nullif(trim(p_user_id), ''), 'guest'),
        coalesce(v_email, ''),
        coalesce(nullif(trim(p_event_type), ''), 'chat_query'),
        lower(coalesce(nullif(trim(p_law_id), ''), 'cpeum')),
        coalesce(p_article_id, ''),
        left(coalesce(p_query_text, ''), 500),
        coalesce(nullif(trim(p_search_mode), ''), 'LOCAL'),
        left(coalesce(p_ai_model, ''), 80),
        coalesce(p_is_voice, false)
    );

    update public.app_users
    set total_queries = total_queries + 1,
        last_seen_at = now()
    where id = p_user_id;
end;
$$;

grant execute on function public.record_user_signin(text, text, text, text, text, text, text) to anon, authenticated;
grant execute on function public.record_consultation_event(text, text, text, text, text, text, text, boolean) to anon, authenticated;
grant execute on function public.is_lexia_admin() to authenticated;
