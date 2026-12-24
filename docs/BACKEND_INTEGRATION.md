# Integración con Backend Compartido y Deep Links

Routine Manager (Android) comparte el backend de **Supabase** y el **proxy de Gemini en Netlify** con la PWA compañera (SetCounter / Routine Manager). Toda la configuración de endpoints se inyecta en tiempo de compilación vía `BuildConfig`.

---

## 1. Configuración de endpoints en compilación

En `app/build.gradle.kts`, cada campo `BuildConfig` se resuelve con este orden de prioridad:

1. `local.properties` (desarrollo local, archivo ignorado por Git)
2. Variable de entorno del sistema (`System.getenv(...)`, útil en CI)
3. Valor por defecto del proyecto compartido

| Propiedad / Env Var | Campo `BuildConfig` | Valor por defecto |
|---|---|---|
| `SUPABASE_URL` | `BuildConfig.SUPABASE_URL` | `https://qwqyreaptobeaslbylgn.supabase.co` |
| `SUPABASE_PUBLISHABLE_KEY` | `BuildConfig.SUPABASE_PUBLISHABLE_KEY` | `sb_publishable_ONk1dw0HCiHa3JtHbKmibQ_Ae9yT1Ly` |
| `AI_CHAT_BASE_URL` | `BuildConfig.AI_CHAT_BASE_URL` | `https://gym-setcounter.netlify.app` |

Para apuntar a un entorno de staging o propio, define las tres propiedades en `local.properties` (ver `local.properties.example`).

---

## 2. Autenticación (Supabase GoTrue)

Implementada en `OkHttpSupabaseAuthApi` y `AuthManager`:

- **Email y contraseña**:
  - `POST /auth/v1/token?grant_type=password`
  - `POST /auth/v1/signup` (soporta confirmación pendiente de email)
  - `POST /auth/v1/token?grant_type=refresh_token`
  - `POST /auth/v1/recover` (redirect a `com.forge.workout://auth/reset`)
  - `PUT /auth/v1/user` (actualización de contraseña)
  - `POST /auth/v1/logout`
- **Google OAuth con PKCE + Chrome Custom Tabs**:
  - Construye URL hacia `GET /auth/v1/authorize?provider=google&redirect_to=...&code_challenge=...&code_challenge_method=S256`.
  - Redirige a `com.forge.workout://auth/callback` y completa intercambio en `POST /auth/v1/token?grant_type=pkce`.
- **Eliminación de cuenta**:
  - `POST /functions/v1/delete-account` con Bearer JWT del usuario autenticado.
- **Almacenamiento de tokens**:
  - `EncryptedAuthTokenStorage` guarda la sesión cifrada con AES-GCM respaldado por Android Keystore en `forge_auth_secure.xml` (excluido de Android Auto Backup).
- **Regla de cabeceras**: la clave `publishableKey` solo se envía en la cabecera `apikey`, nunca en `Authorization` (reservada para el JWT del usuario).

### Requisitos en Supabase Dashboard (Auth → URL Configuration)

Para que OAuth y recuperación de contraseña funcionen en dispositivos reales, las Redirect URLs permitidas en Supabase deben incluir:

- `com.forge.workout://auth/callback`
- `com.forge.workout://auth/reset`
- (o el wildcard `com.forge.workout://auth/*`)

---

## 3. Deep Links y Android App Links

Declarados en `app/src/main/AndroidManifest.xml` sobre `MainActivity`:

| Tipo | URI / Patrón | Uso |
|---|---|---|
| Custom scheme | `com.forge.workout://auth` | Callbacks de OAuth PKCE y reset de contraseña |
| Custom scheme | `com.forge.workout://invite` | Aceptación de invitaciones de coaching |
| Custom scheme | `com.forge.workout://migrate` | Migración única de datos desde la antigua TWA (`LegacyMigrationHelper`) |
| HTTPS App Link (`autoVerify="true"`) | `https://gym-setcounter.netlify.app/invite` | Enlaces de invitación compartidos desde web |
| HTTPS App Link (`autoVerify="true"`) | `https://gym-setcounter.netlify.app/routines` | Enlaces de rutinas compartidas (`#share=`) |
| HTTPS App Link (`autoVerify="true"`) | `https://gym-setcounter.netlify.app/` | Apertura general de enlaces de la PWA |
| `ACTION_SEND` (`text/plain`) | Texto compartido hacia la app | Importación directa de rutinas compartidas |

> **Nota sobre App Links**: el `applicationId` de la app es `com.routinemanager.app`, que ya coincide con el declarado en `https://gym-setcounter.netlify.app/.well-known/assetlinks.json` (servido por el host web de la PWA). Con eso, Android verifica automáticamente los enlaces `https://gym-setcounter.netlify.app/*` cuando la app está firmada con la clave de Play App Signing (ver [RELEASE_AND_SIGNING.md](./RELEASE_AND_SIGNING.md)). Los custom schemes internos (`com.forge.workout://auth` y `com.forge.workout://invite`) se mantienen para compatibilidad con OAuth y enlaces de invitación antiguos.

---

## 4. Sincronización multi-dispositivo (PostgREST + Realtime)

### Tablas y orden estricto de pull (`SyncTable`)

Para respetar las claves foráneas locales en Room, el pull siempre sigue este orden (`SyncTable.kt`):

1. `exercises`
2. `routines`
3. `mesocycles`
4. `sessions`
5. `bodyweight`
6. `measurements`
7. `profiles`
8. `trainer_profiles`

### Contrato wire y resolución de conflictos

- **Transporte REST**:
  - Push/upsert: `POST /rest/v1/<table>?on_conflict=user_id,id`
  - Pull incremental: `GET /rest/v1/<table>` filtrado por `updated_at` contra `sync_cursors`.
- **Formato JSONB (`PwaSyncCodec.kt`)**: codifica/decodifica cada entidad en el sobre JSONB compartido con la PWA (`id`, `updatedAt`, `deletedAt`, `createdAt`, `schemaVersion`, etc.). Para características Android v6/v7 (nuevos `ExerciseKind`, `ModalityConfig` y sub-músculos granulares), escribe siempre valores base compatibles en `kind` (`toPwaBaseWire()`) y `muscleGroups` (`broadGroup`), y almacena las extensiones en campos aditivos `forge*` (`forgeExerciseKind`, `forgeModalityConfig`, `forgeGranularMuscles`).
- **Outbox offline-first**: las mutaciones locales se encolan de forma coalescente en `sync_outbox` (`tableName:entityId`) y los borrados se registran en `sync_tombstones`.
- **Resolución de conflictos**: *Last-Write-Wins* basado en `updatedAt`, marcando conflictos remotos más recientes como `conflict_remote_newer`.
- **Realtime**: `SupabaseRealtimeClient` abre WebSocket Phoenix hacia `/realtime/v1/websocket?apikey=...&vsn=1.0.0` para recibir cambios en tiempo real.

---

## 5. Portal de Coaching (Entrenador / Cliente)

Gestionado por `SupabaseCoachingApi`, `CoachingRealtimeClient` y `AppModeManager`:

- **Tablas adicionales**:
  - `coaching_invitations`: creación, listado y aceptación/revocación de invitaciones por token.
  - `coaching_relationships`: vínculo `trainer_user_id` ↔ `client_user_id`, estado (`pending`, `active`, `paused`, `ended`) y objeto `shareScope` (permisos de lectura por categoría: `routines`, `exercises`, `mesocycles`, `sessions`, `bodyweight`, `measurements`, más `allowEdit` para `routines`, `exercises` y `mesocycles`).
  - `coach_notes`: notas privadas del entrenador por cliente y por sesión.
- **Edición remota autorizada por RLS**: cuando `shareScope.allowEdit` lo permite, el entrenador puede editar `routines`, `exercises` y `mesocycles` del cliente vía PostgREST (`/rest/v1/<table>?id=eq.<id>&user_id=eq.<clientId>`).
- **Realtime dedicado**: `CoachingRealtimeClient` escucha cambios en relaciones, invitaciones, notas y tablas del cliente observado.

---

## 6. Asistente IA con Gemini

Implementado en `OkHttpGeminiClient`, `AiAssistantController` y `ExerciseAiAutofillService`:

### Modo 1 — Proxy alojado en Netlify (por defecto cuando `apiKey` está vacía)

- **Endpoint**: `POST <AI_CHAT_BASE_URL>/.netlify/functions/chat`
- **Request JSON**:
  ```json
  {
    "contents": [...],
    "systemInstruction": "...",
    "tools": [...]
  }
  ```
- **Response JSON**: `{ "text": "...", "functionCalls": [...], "content": {...} }`
- El proxy usa `gemini-2.5-flash` como modelo principal (con fallback a `gemini-2.5-flash-lite` ante 429/5xx/timeout) y aplica un límite de `512_000` bytes por petición y `200` turnos máximo en `contents`.

### Modo 2 — Clave propia (*BYOK*)

- Si el usuario introduce su propia API key de Gemini en Ajustes, se cifra con Android Keystore en `forge_ai_secure.xml` y las peticiones se envían directamente a:
  `POST https://generativelanguage.googleapis.com/v1beta/models/<model>:generateContent?key=<apiKey>`
- Modelos soportados en `AiModels.kt`: `gemini-2.5-flash` (por defecto), `gemini-2.5-flash-lite` y `gemini-2.5-pro`.
