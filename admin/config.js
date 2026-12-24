// Configuración de conexión a Supabase para el Panel Web de Administración LexIA.
// La clave publishable/anon es pública por diseño: la seguridad real se aplica en el servidor
// con Row Level Security (RLS) para que únicamente el administrador autenticado pueda leer datos.
window.LEXIA_ADMIN_CONFIG = {
    SUPABASE_URL: "https://rpkoypjnggoznpkregiw.supabase.co",
    SUPABASE_ANON_KEY: "sb_publishable_4DZ4gvSJ1ptplLGHG8Fx-A_E96fuxFM",
    ADMIN_EMAIL: "rafael.riot.o@gmail.com"
};
