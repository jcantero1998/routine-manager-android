# Release, Firma y Publicación en Google Play

Guía para compilar artefactos de release (`APK` y `AAB`), configurar la firma en local o en GitHub Actions y publicar actualizaciones para la ficha **`com.routinemanager.app`** en Google Play Console (sustituyendo a la TWA anterior de la PWA).

---

## 1. Sustitución de la TWA de Play Store (`com.routinemanager.app`)

- **Application ID**: `com.routinemanager.app` (en `app/build.gradle.kts`, manteniendo el `namespace` Kotlin interno `com.forge.workout`).
- **Misma keystore de subida**: debes firmar el `.aab` con la **misma upload keystore** (`routine-manager-upload.keystore`, alias `android`) usada al crear la app en Play Console.
- **`versionCode` estrictamente creciente**: la TWA anterior usaba `1000 + github.run_number`. Esta app usa por defecto el offset `2000` (`2000 + github.run_number` en CI; `2000` por defecto en local) para quedar por encima de cualquier versión previa de la TWA. Si en Play Console ya hubieras superado ese número, pasa un `-PversionCode` / input `version_code` mayor.
- **Permisos nuevos a declarar en Play Console (App content)** antes de pasar a producción:
  - `FOREGROUND_SERVICE_SPECIAL_USE` (`active_workout_and_rest_timer`): notificación persistente de entrenamiento activo y temporizador de descanso en primer plano.
  - `SCHEDULE_EXACT_ALARM`: disparo puntual de la alerta de fin de descanso con pantalla bloqueada / Doze.
- **Workflow antiguo de TWA en `SetCounter`**: una vez empieces a publicar desde este repositorio, desactiva o elimina `.github/workflows/release-android.yml` en `SetCounter` para evitar que un futuro merge web vuelva a subir una TWA encima de la app nativa.

---

## 2. Generar una keystore (solo si es una ficha nueva)

Si ya tienes la upload keystore (`routine-manager-upload.keystore`), **reutilízala** y no generes otra. Para una app nueva:

```powershell
$KEYSTORE = "$env:USERPROFILE\keystores\routine-manager-upload.keystore"
New-Item -ItemType Directory -Force -Path (Split-Path $KEYSTORE) | Out-Null

keytool -genkeypair `
  -v `
  -keystore $KEYSTORE `
  -alias android `
  -keyalg RSA `
  -keysize 2048 `
  -validity 25000 `
  -storetype PKCS12
```

Guarda la keystore **fuera del repositorio** y realiza copia de seguridad segura.

---

## 3. Configurar la firma local (opcional)

`app/build.gradle.kts` lee la configuración de firma desde `local.properties` o variables de entorno:

| Propiedad / Env Var | Descripción |
|---|---|
| `RELEASE_STORE_FILE` | Ruta al archivo `.keystore` o `.jks` |
| `RELEASE_STORE_PASSWORD` | Contraseña del keystore |
| `RELEASE_KEY_ALIAS` | Alias de la clave (p. ej. `android`) |
| `RELEASE_KEY_PASSWORD` | Contraseña del alias |

Si `RELEASE_STORE_FILE` no está definido o el archivo no existe, el build de release sigue funcionando y genera artefactos sin firmar (`app-release-unsigned.apk`), lo cual permite validar R8/ProGuard en cualquier entorno sin secretos.

---

## 4. Compilar y verificar Release localmente

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"

.\gradlew.bat :app:assembleRelease :app:bundleRelease :wear:assembleRelease :wear:bundleRelease `
  -PversionName="2.0.0" `
  -PversionCode=2000 `
  -PwearVersionCode=102000 `
  --console=plain
```

Salidas generadas:
- **Teléfono (`:app`)**: `app\build\outputs\apk\release\app-release.apk`, `app\build\outputs\bundle\release\app-release.aab`, `app\build\outputs\mapping\release\mapping.txt`
- **Wear OS (`:wear`)**: `wear\build\outputs\apk\release\wear-release.apk`, `wear\build\outputs\bundle\release\wear-release.aab`, `wear\build\outputs\mapping\release\mapping.txt`

Ambos builds `release` tienen `isMinifyEnabled = true` e `isShrinkResources = true` usando `app/proguard-rules.pro` y `wear/proguard-rules.pro` (que preservan modelos `@Serializable`, `:wear-protocol`, entidades/DAOs de Room y reglas de OkHttp). Ambos módulos fijan `bundle.language.enableSplit = false` para conservar EN/ES en instalaciones AAB.

---

## 5. Android App Links (`assetlinks.json`)

El dominio `https://gym-setcounter.netlify.app/.well-known/assetlinks.json` (servido desde el repo de la PWA) **ya incluye** `package_name: "com.routinemanager.app"` con la huella SHA-256 de Play App Signing. Al mantener `applicationId = "com.routinemanager.app"` y la misma ficha de Play Store, los enlaces `https://gym-setcounter.netlify.app/invite`, `/routines` y `/` seguirán abriendo directamente la app nativa sin selector de navegador.

---

## 6. Releases y subida automática a Google Play (`.github/workflows/release.yml`)

El workflow `.github/workflows/release.yml`:
- Se ejecuta en tags `v*` (compila y publica en `internal` y `wear:internal`) o manualmente mediante **Run workflow (`workflow_dispatch`)** con inputs `version_name`, `version_code`, `publish_to_play`, `track` (`internal`/`alpha`/`beta`/`production`), `dry_run` y `publish_wear` (por defecto `true`).
- Ejecuta `testAll` antes de compilar y usa [`scripts/play-publish.mjs`](../scripts/play-publish.mjs) para subir los `.aab` de teléfono y Wear OS vía Google Play Android Publisher API v3 imprimiendo cualquier error real de la API.
- Los gráficos de ficha de Play Store se generan y suben con [`.github/workflows/play-store-graphics.yml`](../.github/workflows/play-store-graphics.yml), [`scripts/generate-play-store-assets.py`](../scripts/generate-play-store-assets.py) y [`scripts/play-upload-graphics.mjs`](../scripts/play-upload-graphics.mjs).
- Los títulos ASO (máx. 30 caracteres, manteniendo el nombre corto `"Routine Manager"` en el icono del móvil y Wear OS) se gestionan en [`store-assets/play-store/listing.json`](../store-assets/play-store/listing.json) y se actualizan preservando descripciones existentes con [`.github/workflows/play-store-listing.yml`](../.github/workflows/play-store-listing.yml) y [`scripts/play-update-listing.mjs`](../scripts/play-update-listing.mjs).

### Los 5 Secrets en GitHub

Codifica tu upload keystore en Base64 (PowerShell):

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\keystores\routine-manager-upload.keystore")) | Set-Clipboard
```

Añade en **GitHub → Settings → Secrets and variables → Actions** los 5 secrets (puedes reutilizar exactamente los mismos valores que ya usabas en `SetCounter`):

| Secret | Uso |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | Upload keystore codificada en base64 |
| `ANDROID_KEYSTORE_PASSWORD` | Contraseña del keystore |
| `ANDROID_KEY_ALIAS` | Alias de firma (`android`) |
| `ANDROID_KEY_PASSWORD` | Contraseña del alias |
| `PLAY_SERVICE_ACCOUNT_JSON` | JSON (o base64 de JSON) de la Service Account invitada en Play Console |

### Flujo recomendado para el primer release nativo

1. Ejecuta **Run workflow** con `publish_to_play: true`, `track: internal` y `dry_run: true` para validar credenciales, firma y AAB sin publicar nada.
2. Vuelve a ejecutar con `publish_to_play: true`, `track: internal` y `dry_run: false`.
3. Prueba la actualización real en tu dispositivo desde Play Store (pista *Internal testing*) sobre una instalación previa de la TWA antes de promover a *Production*.

---

## 7. App compañera de Wear OS (`wear/`) en Google Play

- **Mismo `applicationId` (`com.routinemanager.app`) y misma upload keystore**: tanto el móvil (`:app`) como el reloj (`:wear`) se firman con la misma keystore para que Wearable Data Layer reconozca ambos extremos y compartan ficha en Play Store.
- **`versionCode` separado para no colisionar**: el módulo `:wear` usa `wearVersionCode = 100000 + versionCode` (por ejemplo, `2100` en móvil y `102100` en reloj, con el mismo `versionName`).
- **Pista dedicada (`wear:<track>`)**: `.github/workflows/release.yml` intenta publicar `wear/build/outputs/bundle/release/wear-release.aab` en `wear:internal` (o `wear:<track>`) con `continue-on-error: true` para no bloquear al móvil si aún no está habilitado el factor de forma **Wear OS** en Google Play Console. Además, `wear-release.aab` siempre queda adjunto en los artefactos del run.
- **Activación única en Google Play Console**: en **Pruebas y lanzamiento → Configuración → Configuración avanzada → Factores de forma**, añade **Wear OS**, configura la pista `Wear OS` correspondiente (y capturas si pasa a producción) para que las siguientes subidas por API en `wear:internal` / `wear:production` entren automáticamente.
