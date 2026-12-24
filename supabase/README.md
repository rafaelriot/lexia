# Configuración de Supabase (Gratis) para LexIA Admin

Con estos 4 pasos activas la base de datos gratuita de Supabase y el panel web exclusivo para `rafael.riot.o@gmail.com`:

## 1. Crear proyecto en Supabase
1. Entra a https://supabase.com y crea un proyecto gratuito (Free Tier).
2. Ve a **Project Settings → API** y copia:
   - **Project URL** (`https://xxxxx.supabase.co`)
   - **anon public key** (`eyJhbGci...`)

## 2. Ejecutar el esquema SQL y seguridad RLS
1. En el menú izquierdo de Supabase abre **SQL Editor → New Query**.
2. Pega todo el contenido de `supabase/schema.sql` y pulsa **Run**.
3. Esto crea las tablas `app_users` y `app_consultations`, las funciones RPC seguras y el bloqueo RLS para que **solo `rafael.riot.o@gmail.com`** pueda leer datos.

## 3. Crear la contraseña del administrador en Supabase Auth
1. Ve a **Authentication → Users → Add user → Create new user**.
2. Correo: `rafael.riot.o@gmail.com`
3. Elige una contraseña segura y marca **Auto Confirm User**.

## 4. Conectar el Panel Web y la App Android
- **Panel Web (`/admin/`):**
  - Puedes pegar la URL y la `anon key` directamente en `admin/config.js` (y subirlo a GitHub Pages — la `anon key` es pública por diseño porque RLS bloquea cualquier lectura sin login de admin), **o** introducirlas desde la pantalla de configuración del propio panel `/admin/`.
- **App Android:**
  - Agrega en `android/local.properties`:
    ```properties
    SUPABASE_URL=https://xxxxx.supabase.co
    SUPABASE_ANON_KEY=eyJhbGci...
    ```
  - Vuelve a compilar el APK (`.\gradlew.bat assembleDebug`). A partir de ese momento cada registro/login y cada consulta se sincronizarán automáticamente con Supabase.
