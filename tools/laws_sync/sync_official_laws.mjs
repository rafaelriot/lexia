import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { fileURLToPath } from 'node:url';
import * as pdfjsLib from 'pdfjs-dist/legacy/build/pdf.mjs';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const CACHE_DIR = path.join(__dirname, 'cache');
const ASSETS_DIR = path.resolve(__dirname, '../../android/app/src/main/assets/laws');

export const LAWS = [
  {
    lawId: 'cpeum',
    shortName: 'CPEUM',
    expectedMax: 136,
    url: 'https://www.diputados.gob.mx/LeyesBiblio/pdf/CPEUM.pdf',
    sentinel: { num: '16', mustContain: 'molestado' }
  },
  {
    lawId: 'cnpp',
    shortName: 'CNPP',
    expectedMax: 490,
    url: 'https://www.diputados.gob.mx/LeyesBiblio/pdf/CNPP.pdf',
    sentinel: { num: '146', mustContain: 'flagrancia' }
  },
  {
    lawId: 'cpf',
    shortName: 'CPF',
    expectedMax: 429,
    url: 'https://www.diputados.gob.mx/LeyesBiblio/pdf/CPF.pdf',
    sentinel: { num: '15', mustContain: 'defensa' }
  },
  {
    lawId: 'amparo',
    shortName: 'Ley de Amparo',
    expectedMax: 271,
    url: 'https://www.diputados.gob.mx/LeyesBiblio/pdf/LAmp.pdf',
    sentinel: { num: '1', mustContain: 'amparo' }
  },
  {
    lawId: 'ccf',
    shortName: 'CCF',
    expectedMax: 3044,
    url: 'https://www.diputados.gob.mx/LeyesBiblio/pdf/CCF.pdf',
    sentinel: { num: '1', mustContain: 'República' }
  },
  {
    lawId: 'cnpcyf',
    shortName: 'CNPCyF',
    expectedMax: 1191,
    url: 'https://www.diputados.gob.mx/LeyesBiblio/pdf/CNPCF.pdf',
    sentinel: { num: '1', mustContain: 'orden' }
  },
  {
    lawId: 'lft',
    shortName: 'LFT',
    expectedMax: 1010,
    url: 'https://www.diputados.gob.mx/LeyesBiblio/pdf/LFT.pdf',
    sentinel: { num: '1', mustContain: 'observancia' }
  },
  {
    lawId: 'cpet',
    shortName: 'CP Tabasco',
    expectedMax: 369,
    url: 'https://congresotabasco.gob.mx/wp-content/uploads/2026/09/Codigo-Penal-para-el-Estado-de-Tabasco.pdf',
    sentinel: { num: '1', mustContain: 'Tabasco' }
  },
  {
    lawId: 'ccet',
    shortName: 'CC Tabasco',
    expectedMax: 3227,
    url: 'https://congresotabasco.gob.mx/wp-content/uploads/2026/09/Codigo-Civil-para-el-Estado-de-Tabasco.pdf',
    sentinel: { num: '1', mustContain: 'Tabasco' }
  }
];

async function downloadPdf(law) {
  fs.mkdirSync(CACHE_DIR, { recursive: true });
  const target = path.join(CACHE_DIR, `${law.lawId}.pdf`);
  if (fs.existsSync(target) && fs.statSync(target).size > 10_000 && !process.argv.includes('--force')) {
    return target;
  }
  const resp = await fetch(law.url, {
    headers: { 'User-Agent': 'LexIA-OfficialLawSync/1.0' }
  });
  if (!resp.ok) {
    throw new Error(`HTTP ${resp.status} descargando ${law.url}`);
  }
  const buf = Buffer.from(await resp.arrayBuffer());
  fs.writeFileSync(target, buf);
  return target;
}

/**
 * Extrae el texto limpio línea por línea de todas las páginas del PDF,
 * descartando encabezados/pies repetitivos de Cámara de Diputados y Congreso de Tabasco.
 */
async function extractPdfLines(pdfPath) {
  const data = new Uint8Array(fs.readFileSync(pdfPath));
  const doc = await pdfjsLib.getDocument({
    data,
    useSystemFonts: true,
    verbosity: pdfjsLib.VerbosityLevel.ERRORS
  }).promise;

  const allLines = [];
  for (let p = 1; p <= doc.numPages; p++) {
    const page = await doc.getPage(p);
    const viewport = page.getViewport({ scale: 1.0 });
    const pageHeight = viewport.height;
    const content = await page.getTextContent();

    // Agrupar items por coordenada Y (redondeada a 2pt) para reconstruir líneas reales
    const rows = new Map();
    for (const item of content.items) {
      if (!('str' in item) || !item.str) continue;
      const y = item.transform[5];
      // Descartar encabezados muy arriba o pies/números de página muy abajo
      if (y > pageHeight - 55 || y < 42) continue;
      const key = Math.round(y / 2) * 2;
      if (!rows.has(key)) rows.set(key, []);
      rows.get(key).push({ x: item.transform[4], w: item.width || 0, str: item.str });
    }

    const sortedYs = [...rows.keys()].sort((a, b) => b - a);
    for (const y of sortedYs) {
      const parts = rows.get(y).sort((a, b) => a.x - b.x);
      let line = '';
      let prevEnd = null;
      for (const pt of parts) {
        if (prevEnd !== null) {
          const gap = pt.x - prevEnd;
          if (gap > 1.6 && !line.endsWith(' ') && !pt.str.startsWith(' ')) {
            line += ' ';
          }
        }
        line += pt.str;
        prevEnd = pt.x + pt.w;
      }
      line = line.replace(/\s+/g, ' ').trim();
      if (!line) continue;
      if (isBoilerplateLine(line)) continue;
      allLines.push(line);
    }
  }
  await doc.destroy();
  return allLines;
}

function isBoilerplateLine(line) {
  if (/^\d+\s+de\s+\d+$/i.test(line)) return true;
  if (/^C[ÁA]MARA DE DIPUTADOS DEL H\.\s+CONGRESO DE LA UNI[ÓO]N/i.test(line)) return true;
  if (/^Secretar[íi]a General$/i.test(line)) return true;
  if (/^Secretar[íi]a de Servicios Parlamentarios$/i.test(line)) return true;
  if (/^Coordinaci[óo]n de Servicios de Informaci[óo]n/i.test(line)) return true;
  if (/^[ÚU]ltima Reforma DOF\s+\d{2}-\d{2}-\d{4}$/i.test(line)) return true;
  if (/^H\.\s*CONGRESO DEL ESTADO DE TABASCO/i.test(line)) return true;
  if (/^P[áa]gina\s+\d+\s+de\s+\d+$/i.test(line)) return true;
  return false;
}

/**
 * Divide las líneas extraídas en un mapa de artículos: { "1": "...", "15": "...", "115_bis": "..." }.
 * Se detiene al llegar a la sección de "TRANSITORIOS" / "ARTÍCULOS TRANSITORIOS" para no
 * sobrescribir los artículos principales (1, 2, 3...) con artículos transitorios.
 */
function parseArticles(lines, expectedMax) {
  const articles = new Map();
  let currentKey = null;
  let currentBuf = [];
  let inTransitorios = false;
  let seenArticleCount = 0;

  // Coincide con inicios de artículo:
  // "Artículo 1o.- ...", "Artículo 15.- ...", "ARTÍCULO 115 Bis.- ...", "Artículo 2o. ..."
  const articleStartRe = /^(?:Art[íi]culo|ART[ÍI]CULO)\s+(\d{1,4})(?:\s*[oº°])?(?:\s+(Bis|Ter|Qu[áa]ter|Quintus|Sextus|Septimus|Octavus|Nonus|Decimus)(?:\s+(\d+|[A-Z]))?)?\s*(?:[.\-–—:]|\s|$)(.*)$/i;
  const transitoriosRe = /^(?:ART[ÍI]CULOS\s+)?TRANSITORIOS\b/i;
  const headingBreakRe = /^(?:T[ÍI]TULO|CAP[ÍI]TULO|SECCI[ÓO]N|LIBRO)\s+[IVXLCDM\d]+/i;

  function flushCurrent() {
    if (!currentKey) return;
    const text = cleanArticleText(currentBuf);
    if (!text) return;
    // Si ya existía ese artículo (por ejemplo, en el índice inicial al principio del PDF),
    // preferimos el texto más largo (el cuerpo real, no la línea del índice).
    const prev = articles.get(currentKey);
    if (!prev || text.length > prev.length) {
      articles.set(currentKey, text);
    }
  }

  for (const line of lines) {
    // Una vez que ya leímos varios artículos reales y aparece TRANSITORIOS, cortamos
    if (seenArticleCount >= 10 && transitoriosRe.test(line)) {
      flushCurrent();
      currentKey = null;
      currentBuf = [];
      inTransitorios = true;
      continue;
    }

    if (inTransitorios) {
      // No capturamos artículos transitorios como si fueran el cuerpo principal
      continue;
    }

    const m = articleStartRe.exec(line);
    if (m) {
      const num = parseInt(m[1], 10);
      // Descartar falsos positivos de números de decreto o años
      if (num <= 0 || num > expectedMax + 50) {
        if (currentKey) currentBuf.push(line);
        continue;
      }
      // Si es una referencia dentro de un índice ("Artículo 15 ......... 12"), ignorar
      if (/\.{4,}\s*\d+$/.test(line)) continue;

      const suffix = m[2] ? `_${m[2].toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '')}` : '';
      const subSuffix = m[3] ? `_${m[3].toLowerCase()}` : '';
      const key = `${num}${suffix}${subSuffix}`;
      const rest = (m[4] || '').replace(/^[\s.\-–—:]+/, '').trim();

      flushCurrent();
      currentKey = key;
      currentBuf = rest ? [rest] : [];
      seenArticleCount++;
      continue;
    }

    if (currentKey) {
      // No arrastrar encabezados de TÍTULO/CAPÍTULO al final del artículo anterior
      if (headingBreakRe.test(line)) {
        flushCurrent();
        currentKey = null;
        currentBuf = [];
        continue;
      }
      currentBuf.push(line);
    }
  }

  flushCurrent();
  return Object.fromEntries(articles);
}

function cleanArticleText(lines) {
  if (!lines.length) return '';
  const paragraphs = [];
  let cur = '';

  const newParagraphRe = /^(?:[IVXLCDM]+\.\s*[-–—]?|[a-z]\)|[A-Z]\.\s|P[áa]rrafo\s+(?:reformado|adicionado|derogado)|Fracci[óo]n\s+(?:reformada|adicionada|derogada)|Inciso\s+(?:reformado|adicionado)|Art[íi]culo\s+(?:reformado|adicionado|derogado)|Reforma\s+publicada|\d+\.\s)/;

  for (const raw of lines) {
    const line = raw.trim();
    if (!line) continue;
    // Omitir notas editoriales repetitivas muy cortas de reforma entre líneas si se prefiere conservar el texto limpio
    if (newParagraphRe.test(line) && cur) {
      paragraphs.push(cur.trim());
      cur = line;
    } else if (!cur) {
      cur = line;
    } else if (cur.endsWith('-') && !cur.endsWith(' -')) {
      // Unir palabra cortada con guion al final de línea
      cur = cur.slice(0, -1) + line;
    } else {
      cur += ' ' + line;
    }
  }
  if (cur.trim()) paragraphs.push(cur.trim());

  return paragraphs.join('\n\n').replace(/[ \t]{2,}/g, ' ').trim();
}

function extractLastReformDate(lines) {
  for (const line of lines.slice(0, 60)) {
    const m = /[ÚU]ltima\s+Reforma\s+(?:DOF|POE)?\s*[:.]?\s*(\d{2}[-/]\d{2}[-/]\d{4})/i.exec(line);
    if (m) return `DOF ${m[1]}`;
    const m2 = /(\d{1,2}\s+de\s+[a-záéíóú]+\s+de\s+20\d{2})/i.exec(line);
    if (m2 && /reforma|publicad|decreto/i.test(line)) return m2[1];
  }
  return 'Vigente 2026';
}

async function processLaw(law) {
  const start = Date.now();
  process.stdout.write(`→ [${law.lawId}] Descargando ${law.shortName}... `);
  const pdfPath = await downloadPdf(law);
  process.stdout.write('extrayendo texto... ');
  const lines = await extractPdfLines(pdfPath);
  const articles = parseArticles(lines, law.expectedMax);
  const numericCount = Object.keys(articles).filter((k) => /^\d+$/.test(k)).length;
  const totalCount = Object.keys(articles).length;
  const lastReformDate = extractLastReformDate(lines);

  const payload = {
    lawId: law.lawId,
    shortName: law.shortName,
    sourceUrl: law.url,
    lastReformDate,
    downloadedAt: new Date().toISOString().slice(0, 10),
    articleCount: totalCount,
    articles
  };

  fs.mkdirSync(ASSETS_DIR, { recursive: true });
  const jsonBytes = Buffer.from(JSON.stringify(payload), 'utf8');
  const gzBytes = zlib.gzipSync(jsonBytes, { level: 9 });
  const outFile = path.join(ASSETS_DIR, `${law.lawId}.json.gz`);
  fs.writeFileSync(outFile, gzBytes);

  const sentinelText = articles[law.sentinel.num] || '';
  const sentinelOk = sentinelText.toLowerCase().includes(law.sentinel.mustContain.toLowerCase());
  const elapsed = ((Date.now() - start) / 1000).toFixed(1);
  console.log(
    `OK (${numericCount}/${law.expectedMax} arts numéricos, ${totalCount} totales, ` +
    `${(gzBytes.length / 1024).toFixed(0)} KB gz, centinela Art.${law.sentinel.num}=${sentinelOk ? 'OK' : 'WARN'}, ${elapsed}s)`
  );

  return {
    lawId: law.lawId,
    numericCount,
    totalCount,
    expectedMax: law.expectedMax,
    gzKb: Math.round(gzBytes.length / 1024),
    sentinelOk,
    lastReformDate
  };
}

async function main() {
  const filterArg = process.argv.find((a) => a.startsWith('--only='));
  const onlyIds = filterArg ? filterArg.replace('--only=', '').split(',') : null;
  const targets = onlyIds ? LAWS.filter((l) => onlyIds.includes(l.lawId)) : LAWS;

  const summary = [];
  for (const law of targets) {
    try {
      summary.push(await processLaw(law));
    } catch (err) {
      console.error(`FAIL [${law.lawId}]: ${err.message}`);
      summary.push({ lawId: law.lawId, error: err.message });
    }
  }

  const totalKb = summary.reduce((acc, s) => acc + (s.gzKb || 0), 0);
  console.log(`\nResumen: ${summary.filter((s) => !s.error).length}/${targets.length} leyes generadas · Tamaño total assets: ${totalKb} KB (${(totalKb / 1024).toFixed(2)} MB)`);
}

main().catch((e) => {
  console.error(e);
  process.exit(1);
});
