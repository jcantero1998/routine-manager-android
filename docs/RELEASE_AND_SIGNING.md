# Release, Firma y Publicación

Guía para compilar artefactos de release (`APK` y `AAB`), configurar la firma en local o en GitHub Actions y verificar App Links.

---

## 1. Generar una keystore de subida (una sola vez)

Guarda la keystore **fuera del repositorio** (nunca la commitees) y realiza copia de seguridad en un lugar seguro.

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

---

## 2. Configurar la firma local (opcional)

`app/build.gradle.kts` lee la configuración de firma desde `local.properties` o variables de entorno:

| Propiedad / Env Var | Descripción |
|---|---|
| `RELEASE_STORE_FILE` | Ruta al archivo `.keystore` o `.jks` |
| `RELEASE_STORE_PASSWORD` | Contraseña del keystore |
| `RELEASE_KEY_ALIAS` | Alias de la clave (p. ej. `android`) |
| `RELEASE_KEY_PASSWORD` | Contraseña del alias |

Si `RELEASE_STORE_FILE` no está definido o el archivo no existe, el build de release sigue funcionando y genera artefactos sin firmar (`app-release-unsigned.apk`), lo cual permite validar R8/ProGuard en cualquier entorno sin secretos.

---

## 3. Compilar y verificar Release localmente

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"

.\gradlew.bat assembleRelease bundleRelease `
  -PversionName="1.0.0" `
  -PversionCode=1 `
  --console=plain
```

Salidas generadas:
- **APK**: `app\build\outputs\apk\release\app-release.apk` (o `app-release-unsigned.apk` si no hay keystore)
- **AAB**: `app\build\outputs\bundle\release\app-release.aab`
- **Mapping R8/ProGuard**: `app\build\outputs\mapping\release\mapping.txt`

El build `release` tiene `isMinifyEnabled = true` e `isShrinkResources = true` usando `app/proguard-rules.pro` (que preserva modelos `@Serializable`, entidades/DAOs de Room y reglas de OkHttp).

---

## 4. Verificar huella SHA-256 para Android App Links (`assetlinks.json`)

Si distribuyes por Google Play (Play App Signing) o mediante APK firmado directo, obtén el SHA-256 del certificado final de distribución:

```powershell
keytool -list -v -keystore $KEYSTORE -alias android
```

En el servidor web que aloja `https://gym-setcounter.netlify.app/.well-known/assetlinks.json` (en el repositorio de la PWA), asegúrate de incluir la entrada para `com.forge.workout` si quieres que los enlaces `https://gym-setcounter.netlify.app/invite`, `/routines` y `/` abran la app nativa directamente sin barra ni diálogo de selección:

```json
{
  "relation": ["delegate_permission/common.handle_all_urls"],
  "target": {
    "namespace": "android_app",
    "package_name": "com.forge.workout",
    "sha256_cert_fingerprints": [
      "AA:BB:CC:..."
    ]
  }
}
```

---

## 5. Releases automatizados en GitHub Actions (`.github/workflows/release.yml`)

El workflow `.github/workflows/release.yml` se ejecuta al crear un tag `v*` o manualmente mediante **Run workflow (`workflow_dispatch`)** con parámetros opcionales `version_name` y `version_code`.

### Secrets recomendados en GitHub

Codifica tu keystore en Base64 (PowerShell):

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\keystores\routine-manager-upload.keystore")) | Set-Clipboard
```

Añade en **GitHub → Settings → Secrets and variables → Actions**:

| Secret | Uso |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | Keystore codificada en base64 |
| `ANDROID_KEYSTORE_PASSWORD` | Contraseña del keystore |
| `ANDROID_KEY_ALIAS` | Alias de firma |
| `ANDROID_KEY_PASSWORD` | Contraseña del alias |

Si `ANDROID_KEYSTORE_BASE64` no está configurado aún, el workflow compila los artefactos sin firmar para verificación de build y R8; si está presente, firma tanto el `.aab` como el `.apk` y publica los artefactos junto con `mapping.txt`.
