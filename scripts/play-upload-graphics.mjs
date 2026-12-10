// Sube graficos de ficha de Play Store (telefono, tablet 7", tablet 10" y grafico de funciones)
// a traves de la Google Play Android Publisher API (v3).
//
// Sin dependencias externas: usa solo stdlib de Node 20+ (crypto para JWT RS256,
// fetch global para las llamadas HTTP). Mismo contrato y manejo de errores que
// `scripts/play-publish.mjs`.
//
// Uso:
//   node scripts/play-upload-graphics.mjs \
//     --package com.routinemanager.app \
//     [--assets-dir store-assets/play-store] \
//     [--languages auto | es-ES,en-US | es-419=es,en-GB=en] \
//     [--include-feature-graphic true|false] \
//     [--include-screenshots true|false] \
//     [--include-tablet-7 true|false] \
//     [--include-tablet-10 true|false] \
//     [--dry-run]
//
// Env vars:
//   - SERVICE_ACCOUNT_JSON: JSON de la cuenta de servicio de Google (crudo o base64).

import { readdir, readFile } from 'node:fs/promises';
import { createSign } from 'node:crypto';
import { join } from 'node:path';

const API = 'https://androidpublisher.googleapis.com/androidpublisher/v3/applications';
const UPLOAD = 'https://androidpublisher.googleapis.com/upload/androidpublisher/v3/applications';
const TOKEN_URI = 'https://oauth2.googleapis.com/token';
const SCOPE = 'https://www.googleapis.com/auth/androidpublisher';

const FEATURE_GRAPHIC_NAME = 'feature_graphic.png';
const TABLET_SUBDIR = 'tablet';
const WEAR_SUBDIR = 'wear';
const MAX_PHONE_SCREENSHOTS = 8;
const MAX_TABLET_SCREENSHOTS = 8;
const MAX_WEAR_SCREENSHOTS = 8;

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

function printUsage() {
  console.log(`Uso:
  node scripts/play-upload-graphics.mjs \\
    --package <applicationId> \\
    [--assets-dir store-assets/play-store] \\
    [--languages auto | es-ES,en-US | es-419=es,en-GB=en] \\
    [--include-feature-graphic true|false] \\
    [--include-screenshots true|false] \\
    [--include-tablet-7 true|false] \\
    [--include-tablet-10 true|false] \\
    [--include-wear true|false] \\
    [--dry-run]`);
}

function parseBooleanFlag(value, flagName) {
  if (value === undefined) fail(`Falta valor booleano para ${flagName}`);
  const norm = String(value).trim().toLowerCase();
  if (norm === 'true' || norm === '1' || norm === 'yes') return true;
  if (norm === 'false' || norm === '0' || norm === 'no') return false;
  fail(`Valor booleano invalido para ${flagName}: '${value}' (usa true|false)`);
}

function parseArgs(argv) {
  const args = {
    assetsDir: 'store-assets/play-store',
    languages: 'auto',
    includeFeatureGraphic: true,
    includeScreenshots: true,
    includeTablet7: true,
    includeTablet10: true,
    includeWear: true,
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
      case '--assets-dir':
        args.assetsDir = argv[++i];
        break;
      case '--languages':
        args.languages = argv[++i];
        break;
      case '--include-feature-graphic':
        args.includeFeatureGraphic = parseBooleanFlag(argv[++i], '--include-feature-graphic');
        break;
      case '--include-screenshots':
        args.includeScreenshots = parseBooleanFlag(argv[++i], '--include-screenshots');
        break;
      case '--include-tablet-7':
        args.includeTablet7 = parseBooleanFlag(argv[++i], '--include-tablet-7');
        break;
      case '--include-tablet-10':
        args.includeTablet10 = parseBooleanFlag(argv[++i], '--include-tablet-10');
        break;
      case '--include-wear':
        args.includeWear = parseBooleanFlag(argv[++i], '--include-wear');
        break;
      case '--dry-run':
        args.dryRun = true;
        break;
      default:
        fail(`Argumento desconocido: ${arg}`);
    }
  }
  if (!args.packageName) fail('Falta --package');
  if (
    !args.includeFeatureGraphic &&
    !args.includeScreenshots &&
    !args.includeTablet7 &&
    !args.includeTablet10 &&
    !args.includeWear
  ) {
    fail(
      'Debes habilitar al menos uno entre --include-feature-graphic, --include-screenshots, ' +
        '--include-tablet-7, --include-tablet-10 y --include-wear.',
    );
  }
  return args;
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
  } else if (options.png !== undefined) {
    headers['Content-Type'] = 'image/png';
    body = options.png;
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
        console.log(`Omitiendo idioma sin pack dedicado: '${locale}' (no se modifican sus capturas).`);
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

async function readPackAssets(assetsDir, pack, options) {
  const { includeFeatureGraphic, includeScreenshots, includeTablet7, includeTablet10, includeWear } = options;
  const packDir = join(assetsDir, pack);
  const entries = await readdir(packDir).catch((e) =>
    fail(`No se pudo leer el directorio del pack '${packDir}': ${e.message}`),
  );
  const pngFiles = entries.filter((f) => f.toLowerCase().endsWith('.png')).sort();

  let featureGraphic = null;
  if (includeFeatureGraphic) {
    if (!pngFiles.includes(FEATURE_GRAPHIC_NAME)) {
      fail(`Falta ${FEATURE_GRAPHIC_NAME} en '${packDir}'.`);
    }
    const fgPath = join(packDir, FEATURE_GRAPHIC_NAME);
    featureGraphic = { name: FEATURE_GRAPHIC_NAME, bytes: await readFile(fgPath) };
  }

  const screenshots = [];
  if (includeScreenshots) {
    const shotNames = pngFiles.filter((f) => f !== FEATURE_GRAPHIC_NAME);
    if (shotNames.length === 0) {
      fail(`No hay capturas de telefono (*.png) en '${packDir}'.`);
    }
    if (shotNames.length > MAX_PHONE_SCREENSHOTS) {
      fail(
        `Hay ${shotNames.length} capturas en '${packDir}' y Google Play admite maximo ${MAX_PHONE_SCREENSHOTS}.`,
      );
    }
    for (const name of shotNames) {
      screenshots.push({ name, bytes: await readFile(join(packDir, name)) });
    }
  }

  const tabletScreenshots = [];
  if (includeTablet7 || includeTablet10) {
    const tabletDir = join(packDir, TABLET_SUBDIR);
    const tabletEntries = await readdir(tabletDir).catch((e) =>
      fail(`No se pudo leer el directorio tablet '${tabletDir}': ${e.message}`),
    );
    const tabletNames = tabletEntries.filter((f) => f.toLowerCase().endsWith('.png')).sort();
    if (tabletNames.length === 0) {
      fail(`No hay capturas tablet (*.png) en '${tabletDir}'.`);
    }
    if (tabletNames.length > MAX_TABLET_SCREENSHOTS) {
      fail(
        `Hay ${tabletNames.length} capturas en '${tabletDir}' y Google Play admite maximo ${MAX_TABLET_SCREENSHOTS}.`,
      );
    }
    for (const name of tabletNames) {
      tabletScreenshots.push({ name, bytes: await readFile(join(tabletDir, name)) });
    }
  }

  const wearScreenshots = [];
  if (includeWear) {
    const wearDir = join(packDir, WEAR_SUBDIR);
    const wearEntries = await readdir(wearDir).catch((e) =>
      fail(`No se pudo leer el directorio wear '${wearDir}': ${e.message}`),
    );
    const wearNames = wearEntries.filter((f) => f.toLowerCase().endsWith('.png')).sort();
    if (wearNames.length === 0) {
      fail(`No hay capturas Wear OS (*.png) en '${wearDir}'.`);
    }
    if (wearNames.length > MAX_WEAR_SCREENSHOTS) {
      fail(
        `Hay ${wearNames.length} capturas en '${wearDir}' y Google Play admite maximo ${MAX_WEAR_SCREENSHOTS}.`,
      );
    }
    for (const name of wearNames) {
      wearScreenshots.push({ name, bytes: await readFile(join(wearDir, name)) });
    }
  }

  return { featureGraphic, screenshots, tabletScreenshots, wearScreenshots };
}

async function replaceScreenshotSeries({
  pkg,
  editId,
  playLang,
  langEnc,
  imageType,
  items,
  token,
}) {
  const delShots = await call(
    `images.deleteAll(${playLang}/${imageType})`,
    'DELETE',
    `${API}/${pkg}/edits/${editId}/listings/${langEnc}/${imageType}`,
    token,
    { allow404: true },
  );
  const deletedCount = delShots.notFound ? 0 : (delShots.deleted?.length ?? 0);
  console.log(`  ${imageType} anteriores eliminadas (cantidad=${deletedCount}).`);

  for (let idx = 0; idx < items.length; idx += 1) {
    const shot = items[idx];
    const uploaded = await call(
      `images.upload(${playLang}/${imageType}/${shot.name})`,
      'POST',
      `${UPLOAD}/${pkg}/edits/${editId}/listings/${langEnc}/${imageType}?uploadType=media`,
      token,
      { png: shot.bytes },
    );
    console.log(
      `  [${imageType} ${idx + 1}/${items.length}] ${shot.name} -> id=${uploaded.image?.id ?? '(ok)'}`,
    );
  }
}

async function main() {
  const args = parseArgs(process.argv.slice(2));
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
    // 2) Leer idiomas configurados en la ficha de Play Console.
    const listingsRes = await call(
      'listings.list',
      'GET',
      `${API}/${pkg}/edits/${editId}/listings`,
      token,
    );
    const storeListings = listingsRes.listings ?? [];
    const targets = resolveTargetMappings(args.languages, storeListings);
    console.log(
      `Idiomas objetivo a actualizar: ${targets.map((t) => `${t.playLang} <- ${t.pack}/`).join(', ')}`,
    );

    // Pre-cargar y validar archivos locales antes de modificar nada en Play.
    const assetsByPack = new Map();
    for (const { pack } of targets) {
      if (!assetsByPack.has(pack)) {
        assetsByPack.set(
          pack,
          await readPackAssets(args.assetsDir, pack, {
            includeFeatureGraphic: args.includeFeatureGraphic,
            includeScreenshots: args.includeScreenshots,
            includeTablet7: args.includeTablet7,
            includeTablet10: args.includeTablet10,
            includeWear: args.includeWear,
          }),
        );
      }
    }

    // 3) Reemplazar graficos por cada idioma.
    for (const { playLang, pack } of targets) {
      const langEnc = encodeURIComponent(playLang);
      const { featureGraphic, screenshots, tabletScreenshots, wearScreenshots } = assetsByPack.get(pack);
      console.log(`\n=== Actualizando ficha '${playLang}' con pack '${pack}/' ===`);

      if (args.includeFeatureGraphic && featureGraphic) {
        const delFg = await call(
          `images.deleteAll(${playLang}/featureGraphic)`,
          'DELETE',
          `${API}/${pkg}/edits/${editId}/listings/${langEnc}/featureGraphic`,
          token,
          { allow404: true },
        );
        const deletedFgCount = delFg.notFound ? 0 : (delFg.deleted?.length ?? 0);
        console.log(`  featureGraphic anterior eliminado (cantidad=${deletedFgCount}).`);

        const uploadedFg = await call(
          `images.upload(${playLang}/featureGraphic)`,
          'POST',
          `${UPLOAD}/${pkg}/edits/${editId}/listings/${langEnc}/featureGraphic?uploadType=media`,
          token,
          { png: featureGraphic.bytes },
        );
        console.log(
          `  featureGraphic subido: ${featureGraphic.name} -> id=${uploadedFg.image?.id ?? '(ok)'}`,
        );
      }

      if (args.includeScreenshots) {
        await replaceScreenshotSeries({
          pkg,
          editId,
          playLang,
          langEnc,
          imageType: 'phoneScreenshots',
          items: screenshots,
          token,
        });
      }

      if (args.includeTablet7) {
        await replaceScreenshotSeries({
          pkg,
          editId,
          playLang,
          langEnc,
          imageType: 'sevenInchScreenshots',
          items: tabletScreenshots,
          token,
        });
      }

      if (args.includeTablet10) {
        await replaceScreenshotSeries({
          pkg,
          editId,
          playLang,
          langEnc,
          imageType: 'tenInchScreenshots',
          items: tabletScreenshots,
          token,
        });
      }

      if (args.includeWear) {
        await replaceScreenshotSeries({
          pkg,
          editId,
          playLang,
          langEnc,
          imageType: 'wearScreenshots',
          items: wearScreenshots,
          token,
        });
      }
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
