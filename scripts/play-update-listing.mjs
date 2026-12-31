// Actualiza los textos ASO (titulo hasta 30 caracteres y, opcionalmente,
// descripcion corta/larga) de la ficha de Play Store a traves de la
// Google Play Android Publisher API (v3), sin modificar el nombre corto del
// icono en el movil (`@string/app_name` / `@string/wear_app_name`).
//
// Sin dependencias externas: usa solo stdlib de Node 20+ (crypto para JWT RS256,
// fetch global para las llamadas HTTP). Mismo contrato y manejo de errores que
// `scripts/play-publish.mjs` y `scripts/play-upload-graphics.mjs`.
//
// Uso:
//   node scripts/play-update-listing.mjs \
//     --package com.routinemanager.app \
//     [--config store-assets/play-store/listing.json] \
//     [--languages auto | es-ES,en-US | es-419=es,en-GB=en] \
//     [--title-es "Routine Manager: Rutinas Gym"] \
//     [--title-en "Routine Manager: Gym Workout"] \
//     [--dry-run]
//
// Env vars:
//   - SERVICE_ACCOUNT_JSON: JSON de la cuenta de servicio de Google (crudo o base64).

import { readFile } from 'node:fs/promises';
import { createSign } from 'node:crypto';

const API = 'https://androidpublisher.googleapis.com/androidpublisher/v3/applications';
const TOKEN_URI = 'https://oauth2.googleapis.com/token';
const SCOPE = 'https://www.googleapis.com/auth/androidpublisher';

const MAX_TITLE_LEN = 30;
const MAX_SHORT_DESC_LEN = 80;
const MAX_FULL_DESC_LEN = 4000;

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

function charLength(value) {
  return [...String(value)].length;
}

function printUsage() {
  console.log(`Uso:
  node scripts/play-update-listing.mjs \\
    --package <applicationId> \\
    [--config store-assets/play-store/listing.json] \\
    [--languages auto | es-ES,en-US | es-419=es,en-GB=en] \\
    [--title-es "Routine Manager: Rutinas Gym"] \\
    [--title-en "Routine Manager: Gym Workout"] \\
    [--dry-run]`);
}

function parseArgs(argv) {
  const args = {
    configPath: 'store-assets/play-store/listing.json',
    languages: 'auto',
    titleEs: undefined,
    titleEn: undefined,
    dryRun: false,
  };
  for (let i = 0; i < argv.length; i += 1) {
    const arg = argv[i];
    switch (arg) {
      case '--help':
      case '-h':
        printUsage();
        process.exit(0);
        break;
      case '--package':
        args.packageName = argv[++i];
        break;
      case '--config':
        args.configPath = argv[++i];
        break;
      case '--languages':
        args.languages = argv[++i];
        break;
      case '--title-es':
        args.titleEs = argv[++i];
        break;
      case '--title-en':
        args.titleEn = argv[++i];
        break;
      case '--dry-run':
        args.dryRun = true;
        break;
      default:
        fail(`Argumento desconocido: ${arg}`);
    }
  }
  if (!args.packageName) fail('Falta --package');
  return args;
}

async function loadListingConfig(configPath, args) {
  const raw = await readFile(configPath, 'utf8').catch((e) =>
    fail(`No se pudo leer el archivo de configuracion '${configPath}': ${e.message}`),
  );
  let parsed;
  try {
    parsed = JSON.parse(raw);
  } catch (e) {
    fail(`El archivo '${configPath}' no es JSON valido: ${e.message}`);
  }
  const locales = parsed?.locales;
  if (!locales || typeof locales !== 'object') {
    fail(`Falta el objeto 'locales' en '${configPath}'.`);
  }

  const packs = {};
  for (const [pack, entry] of Object.entries(locales)) {
    if (!entry || typeof entry !== 'object') {
      fail(`La entrada locales.${pack} en '${configPath}' no es un objeto valido.`);
    }
    packs[pack] = { ...entry };
  }

  if (args.titleEs !== undefined) {
    packs.es = { ...(packs.es ?? {}), title: args.titleEs };
  }
  if (args.titleEn !== undefined) {
    packs.en = { ...(packs.en ?? {}), title: args.titleEn };
  }

  for (const [pack, entry] of Object.entries(packs)) {
    validatePackEntry(pack, entry);
  }

  return packs;
}

function validatePackEntry(pack, entry) {
  if (typeof entry.title !== 'string' || entry.title.trim() === '') {
    fail(`El titulo para el pack '${pack}' esta vacio o no es una cadena.`);
  }
  const titleLen = charLength(entry.title);
  if (titleLen > MAX_TITLE_LEN) {
    fail(
      `El titulo para '${pack}' supera el limite de Google Play (${titleLen}/${MAX_TITLE_LEN}): "${entry.title}"`,
    );
  }
  if (entry.shortDescription !== undefined) {
    if (typeof entry.shortDescription !== 'string') {
      fail(`shortDescription para '${pack}' debe ser una cadena.`);
    }
    const shortLen = charLength(entry.shortDescription);
    if (shortLen > MAX_SHORT_DESC_LEN) {
      fail(
        `shortDescription para '${pack}' supera el limite (${shortLen}/${MAX_SHORT_DESC_LEN}).`,
      );
    }
  }
  if (entry.fullDescription !== undefined) {
    if (typeof entry.fullDescription !== 'string') {
      fail(`fullDescription para '${pack}' debe ser una cadena.`);
    }
    const fullLen = charLength(entry.fullDescription);
    if (fullLen > MAX_FULL_DESC_LEN) {
      fail(
        `fullDescription para '${pack}' supera el limite (${fullLen}/${MAX_FULL_DESC_LEN}).`,
      );
    }
  }
}

function loadServiceAccount() {
  const raw = process.env.SERVICE_ACCOUNT_JSON ?? '';
  if (raw.trim() === '') {
    fail(
      'SERVICE_ACCOUNT_JSON esta vacio. Comprueba que el secret PLAY_SERVICE_ACCOUNT_JSON ' +
        'existe y esta referenciado correctamente en el workflow.',
    );
  }
  try {
    return JSON.parse(raw);
  } catch {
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
  }
  const res = await fetch(url, { method, headers, body });
  const text = await res.text();
  if (!res.ok) {
    if (options.allow404 && res.status === 404) {
      return { notFound: true };
    }
    throw new ApiError(stage, res.status, text);
  }
  return text === '' ? {} : JSON.parse(text);
}

function packForLocale(locale, allowFallback = false) {
  const lower = locale.trim().toLowerCase();
  if (lower === 'es' || lower.startsWith('es-') || lower.startsWith('es_')) return 'es';
  if (lower === 'en' || lower.startsWith('en-') || lower.startsWith('en_')) return 'en';
  return allowFallback ? 'en' : null;
}

function resolveTargetMappings(languagesArg, storeListings) {
  const configuredLocales = storeListings.map((l) => l.language).filter(Boolean);
  console.log(
    `Idiomas configurados en Play Console (${configuredLocales.length}): ${
      configuredLocales.length > 0 ? configuredLocales.join(', ') : '(ninguno)'
    }`,
  );

  const raw = String(languagesArg ?? 'auto').trim();
  if (raw === '' || raw.toLowerCase() === 'auto') {
    const mappings = [];
    for (const locale of configuredLocales) {
      const pack = packForLocale(locale, false);
      if (pack) {
        mappings.push({ playLang: locale, pack });
      } else {
        console.log(`Omitiendo idioma sin pack dedicado: '${locale}' (no se modifica su ficha).`);
      }
    }
    if (mappings.length === 0) {
      fail(
        `Ninguno de los idiomas configurados en Play Console (${configuredLocales.join(', ')}) ` +
          "coincide con los packs locales 'es' o 'en'. Pasa --languages explicitamente (ej. es-ES,en-US).",
      );
    }
    return mappings;
  }

  const mappings = [];
  for (const token of raw.split(',')) {
    const entry = token.trim();
    if (!entry) continue;
    if (entry.includes('=')) {
      const [playLangRaw, packRaw] = entry.split('=', 2);
      const playLang = playLangRaw.trim();
      const pack = packRaw.trim();
      if (!playLang || !pack) fail(`Mapeo de idioma invalido: '${entry}'`);
      mappings.push({ playLang, pack });
    } else {
      const pack = packForLocale(entry, true);
      mappings.push({ playLang: entry, pack });
    }
  }
  if (mappings.length === 0) {
    fail('No se especifico ningun idioma valido en --languages.');
  }
  return mappings;
}

async function main() {
  const args = parseArgs(process.argv.slice(2));
  const packs = await loadListingConfig(args.configPath, args);
  const sa = loadServiceAccount();
  console.log(
    `Cuenta de servicio: ${sa.client_email ?? '(desconocida)'} ` +
      `(project_id=${sa.project_id ?? '(desconocido)'})`,
  );

  const token = await getAccessToken(sa);
  const pkg = encodeURIComponent(args.packageName);

  // 1) Abrir un edit.
  const edit = await call('edits.insert', 'POST', `${API}/${pkg}/edits`, token);
  const editId = edit.id;
  console.log(`Edit abierto: ${editId}`);

  try {
    // 2) Leer fichas existentes para preservar shortDescription, fullDescription y video.
    const listingsRes = await call(
      'listings.list',
      'GET',
      `${API}/${pkg}/edits/${editId}/listings`,
      token,
    );
    const storeListings = listingsRes.listings ?? [];
    const existingByLang = new Map(storeListings.map((l) => [l.language, l]));
    const targets = resolveTargetMappings(args.languages, storeListings);
    console.log(
      `Idiomas objetivo a actualizar: ${targets.map((t) => `${t.playLang} <- ${t.pack}`).join(', ')}`,
    );

    // 3) Validar que todos los packs objetivo existen y parchear cada idioma.
    for (const { pack, playLang } of targets) {
      if (!packs[pack]) {
        fail(`No existe configuracion para el pack '${pack}' (idioma '${playLang}') en '${args.configPath}'.`);
      }
      validatePackEntry(pack, packs[pack]);
    }

    for (const { playLang, pack } of targets) {
      const existing = existingByLang.get(playLang) ?? {};
      const desired = packs[pack];
      const langEnc = encodeURIComponent(playLang);

      const merged = {
        language: playLang,
        title: desired.title,
      };
      if (desired.shortDescription !== undefined) {
        merged.shortDescription = desired.shortDescription;
      } else if (existing.shortDescription !== undefined) {
        merged.shortDescription = existing.shortDescription;
      }
      if (desired.fullDescription !== undefined) {
        merged.fullDescription = desired.fullDescription;
      } else if (existing.fullDescription !== undefined) {
        merged.fullDescription = existing.fullDescription;
      }
      if (desired.video !== undefined) {
        merged.video = desired.video;
      } else if (existing.video !== undefined) {
        merged.video = existing.video;
      }

      const oldTitle = existing.title ?? '(sin titulo)';
      console.log(
        `\n[${playLang}] "${oldTitle}" (${charLength(oldTitle)}/${MAX_TITLE_LEN}) -> ` +
          `"${merged.title}" (${charLength(merged.title)}/${MAX_TITLE_LEN})`,
      );
      if (desired.shortDescription === undefined && existing.shortDescription !== undefined) {
        console.log(`  shortDescription preservada (${charLength(existing.shortDescription)}/${MAX_SHORT_DESC_LEN}).`);
      }
      if (desired.fullDescription === undefined && existing.fullDescription !== undefined) {
        console.log(`  fullDescription preservada (${charLength(existing.fullDescription)}/${MAX_FULL_DESC_LEN}).`);
      }

      await call(
        `listings.patch(${playLang})`,
        'PATCH',
        `${API}/${pkg}/edits/${editId}/listings/${langEnc}`,
        token,
        { json: merged },
      );
    }

    // 4) Validar o hacer commit del edit.
    if (args.dryRun) {
      await call('edits.validate', 'POST', `${API}/${pkg}/edits/${editId}:validate`, token);
      await call('edits.delete', 'DELETE', `${API}/${pkg}/edits/${editId}`, token);
      console.log('\nDRY-RUN OK: validado y edit descartado. No se ha publicado nada.');
      return;
    }

    let sentForReview = true;
    try {
      await call(
        'edits.commit',
        'POST',
        `${API}/${pkg}/edits/${editId}:commit?changesNotSentForReview=false`,
        token,
      );
    } catch (e) {
      if (e instanceof ApiError && e.body.includes('changesNotSentForReview')) {
        console.log(
          '\nEl commit requiere changesNotSentForReview=true (Publicacion gestionada activa); reintentando…',
        );
        sentForReview = false;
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

    if (sentForReview) {
      console.log(
        `\nPUBLICADO Y ENVIADO A REVISION en Play Console para ${args.packageName} ` +
          `(${targets.map((t) => t.playLang).join(', ')}).`,
      );
    } else {
      console.log(
        `\nSUBIDO A PLAY CONSOLE (Publicacion gestionada) para ${args.packageName} ` +
          `(${targets.map((t) => t.playLang).join(', ')}). Ve a 'Resumen de publicacion' en Play Console para enviar a revision/publicar.`,
      );
    }
  } catch (err) {
    // Limpieza best-effort del edit abierto si algo falla antes del commit.
    await call('edits.cleanup', 'DELETE', `${API}/${pkg}/edits/${editId}`, token, {
      allow404: true,
    }).catch(() => {});
    throw err;
  }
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
