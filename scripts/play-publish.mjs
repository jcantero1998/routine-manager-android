// Sube un AAB firmado a Google Play via la Android Publisher API (v3), como
// reemplazo directo y TRANSPARENTE de `r0adkll/upload-google-play`.
//
// Por que existe:
//   `r0adkll/upload-google-play` esconde el error real de la Play API detras de
//   un generico "Error: Unknown error occurred.". Este script hace exactamente la
//   misma secuencia (edits.insert -> upload bundle -> tracks.update -> commit) y,
//   cuando algo falla, imprime el status HTTP y el cuerpo de error REAL de Google
//   en el paso concreto donde ocurre. Asi dejamos de adivinar.
//
// Sin dependencias: solo stdlib de Node 20 (crypto para firmar el JWT RS256,
// fetch global para las llamadas). No hace falta `pip`, `openssl` ni googleapis.
//
// Uso:
//   node scripts/play-publish.mjs \
//     --package <applicationId> \
//     --aab <ruta.aab> \
//     --track <internal|alpha|beta|production> \
//     [--status completed|draft|inProgress|halted] \
//     [--priority <0..5>] \
//     [--dry-run]
//
// Env vars:
//   - SERVICE_ACCOUNT_JSON: JSON de la cuenta de servicio de Google. Se tolera
//     tanto JSON crudo como base64 de JSON (error comun al guardar el secret).
//
// `--dry-run` ejecuta insert -> upload -> tracks.update -> validate y luego BORRA
// el edit (no publica nada). Util para validar credenciales/AAB sin tocar la
// pista en vivo.
import { readFile } from 'node:fs/promises';
import { createSign } from 'node:crypto';

const API = 'https://androidpublisher.googleapis.com/androidpublisher/v3/applications';
const UPLOAD = 'https://androidpublisher.googleapis.com/upload/androidpublisher/v3/applications';
const TOKEN_URI = 'https://oauth2.googleapis.com/token';
const SCOPE = 'https://www.googleapis.com/auth/androidpublisher';

/** Error con el cuerpo crudo de la Play API para poder imprimirlo tal cual. */
class ApiError extends Error {
  constructor(stage, status, body) {
    super(`[${stage}] HTTP ${status}\n${body}`);
    this.name = 'ApiError';
    this.stage = stage;
    this.status = status;
    this.body = body;
  }
}

function fail(message) {
  console.error(`ERROR: ${message}`);
  process.exit(2);
}

function parseArgs(argv) {
  const args = {
    status: 'completed',
    priority: undefined,
    dryRun: false,
  };
  for (let i = 0; i < argv.length; i += 1) {
    const arg = argv[i];
    switch (arg) {
      case '--package':
        args.packageName = argv[++i];
        break;
      case '--aab':
        args.aab = argv[++i];
        break;
      case '--track':
        args.track = argv[++i];
        break;
      case '--status':
        args.status = argv[++i];
        break;
      case '--priority':
        args.priority = Number(argv[++i]);
        break;
      case '--dry-run':
        args.dryRun = true;
        break;
      default:
        fail(`Argumento desconocido: ${arg}`);
    }
  }
  if (!args.packageName) fail('Falta --package');
  if (!args.aab) fail('Falta --aab');
  if (!args.track) fail('Falta --track');
  return args;
}

function loadServiceAccount() {
  const raw = process.env.SERVICE_ACCOUNT_JSON ?? '';
  if (raw.trim() === '') {
    fail(
      'SERVICE_ACCOUNT_JSON esta vacio. Comprueba que el secret existe y esta ' +
        'referenciado correctamente en el workflow.',
    );
  }
  try {
    return JSON.parse(raw);
  } catch {
    // Error comun: el secret se guardo en base64 (como el keystore). Lo toleramos.
    try {
      const decoded = Buffer.from(raw, 'base64').toString('utf8');
      const sa = JSON.parse(decoded);
      console.log('nota: SERVICE_ACCOUNT_JSON estaba en base64; se ha decodificado.');
      return sa;
    } catch {
      fail('SERVICE_ACCOUNT_JSON no es JSON valido ni base64 de un JSON.');
    }
  }
}

function base64url(input) {
  return Buffer.from(input).toString('base64url');
}

async function getAccessToken(sa) {
  if (!sa.client_email || !sa.private_key) {
    fail('El JSON de la cuenta de servicio no tiene client_email/private_key.');
  }
  const now = Math.floor(Date.now() / 1000);
  const header = base64url(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
  const claim = base64url(
    JSON.stringify({
      iss: sa.client_email,
      scope: SCOPE,
      aud: TOKEN_URI,
      iat: now,
      exp: now + 3600,
    }),
  );
  const signingInput = `${header}.${claim}`;
  const signer = createSign('RSA-SHA256');
  signer.update(signingInput);
  signer.end();
  const signature = base64url(signer.sign(sa.private_key));
  const jwt = `${signingInput}.${signature}`;

  const res = await fetch(TOKEN_URI, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
      assertion: jwt,
    }),
  });
  const body = await res.text();
  if (!res.ok) {
    throw new ApiError('oauth-token', res.status, body);
  }
  const token = JSON.parse(body).access_token;
  if (!token) {
    throw new ApiError('oauth-token', res.status, `sin access_token en la respuesta: ${body}`);
  }
  return token;
}

async function call(stage, method, url, token, options = {}) {
  const headers = { Authorization: `Bearer ${token}` };
  let body;
  if (options.json !== undefined) {
    headers['Content-Type'] = 'application/json';
    body = JSON.stringify(options.json);
  } else if (options.binary !== undefined) {
    headers['Content-Type'] = 'application/octet-stream';
    body = options.binary;
  }
  const res = await fetch(url, { method, headers, body });
  const text = await res.text();
  if (!res.ok) {
    throw new ApiError(stage, res.status, text);
  }
  return text === '' ? {} : JSON.parse(text);
}

async function main() {
  const args = parseArgs(process.argv.slice(2));
  const sa = loadServiceAccount();
  console.log(
    `Cuenta de servicio: ${sa.client_email ?? '(desconocida)'} ` +
      `(project_id=${sa.project_id ?? '(desconocido)'})`,
  );

  const aabBytes = await readFile(args.aab).catch((e) => fail(`No se pudo leer el AAB: ${e.message}`));
  console.log(`AAB: ${args.aab} (${(aabBytes.length / 1_048_576).toFixed(2)} MB)`);

  const token = await getAccessToken(sa);
  const pkg = encodeURIComponent(args.packageName);

  // 1) Abrir un edit.
  const edit = await call('edits.insert', 'POST', `${API}/${pkg}/edits`, token);
  const editId = edit.id;
  console.log(`Edit abierto: ${editId}`);

  // 2) Subir el bundle (subida de AAB a Play API).
  const bundle = await call(
    'bundles.upload',
    'POST',
    `${UPLOAD}/${pkg}/edits/${editId}/bundles?uploadType=media`,
    token,
    { binary: aabBytes },
  );
  const versionCode = bundle.versionCode;
  console.log(`Bundle subido: versionCode=${versionCode}`);

  // 3) Asignar el versionCode a la pista.
  const release = {
    status: args.status,
    versionCodes: [String(versionCode)],
  };
  if (Number.isFinite(args.priority)) {
    release.inAppUpdatePriority = args.priority;
  }
  await call(
    'tracks.update',
    'PUT',
    `${API}/${pkg}/edits/${editId}/tracks/${encodeURIComponent(args.track)}`,
    token,
    { json: { track: args.track, releases: [release] } },
  );
  console.log(`Pista '${args.track}' actualizada (status=${args.status}).`);

  if (args.dryRun) {
    await call('edits.validate', 'POST', `${API}/${pkg}/edits/${editId}:validate`, token);
    await call('edits.delete', 'DELETE', `${API}/${pkg}/edits/${editId}`, token);
    console.log('DRY-RUN OK: validado y edit descartado. No se ha publicado nada.');
    return;
  }

  // 4) Commit. Si Google exige changesNotSentForReview, reintentamos con true.
  try {
    await call(
      'edits.commit',
      'POST',
      `${API}/${pkg}/edits/${editId}:commit?changesNotSentForReview=false`,
      token,
    );
  } catch (e) {
    if (e instanceof ApiError && e.body.includes('changesNotSentForReview')) {
      console.log('El commit requiere changesNotSentForReview=true; reintentando…');
      await call(
        'edits.commit-retry',
        'POST',
        `${API}/${pkg}/edits/${editId}:commit?changesNotSentForReview=true`,
        token,
      );
    } else {
      throw e;
    }
  }
  console.log(`PUBLICADO: versionCode=${versionCode} en la pista '${args.track}' (${args.status}).`);
}

main().catch((e) => {
  if (e instanceof ApiError) {
    console.error('\n===== ERROR REAL DE LA GOOGLE PLAY API =====');
    console.error(e.message);
    console.error('============================================');
  } else {
    console.error(e);
  }
  process.exit(1);
});
