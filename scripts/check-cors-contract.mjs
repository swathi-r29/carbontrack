import fs from 'node:fs';
import path from 'node:path';

const root = process.cwd();
const corsFile = path.join(root, 'backend/src/main/java/com/carbontrack/backend/security/GlobalCorsFilter.java');
const frontendSrc = path.join(root, 'frontend/src');

const corsSource = fs.readFileSync(corsFile, 'utf8');
const listMatch = corsSource.match(/ALLOWED_HEADERS\s*=\s*List\.of\(([\s\S]*?)\);/);
if (!listMatch) {
  console.error('Could not parse GlobalCorsFilter.ALLOWED_HEADERS');
  process.exit(1);
}

const allowedHeaders = new Set(
  [...listMatch[1].matchAll(/"([^"]+)"/g)].map((m) => m[1].toLowerCase())
);

const missing = [];

function walk(dir) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      walk(full);
    } else if (/\.(js|jsx|ts|tsx)$/.test(entry.name)) {
      const content = fs.readFileSync(full, 'utf8');
      const rel = path.relative(root, full);

      // Detect headers['X-Foo'] = ...
      for (const m of content.matchAll(/\.headers\[\s*['"]([^'"]+)['"]\s*\]\s*=/g)) {
        const header = m[1];
        if (!allowedHeaders.has(header.toLowerCase())) {
          missing.push(`${rel}: ${header}`);
        }
      }

      // Detect headers: { 'X-Foo': ... }
      for (const block of content.matchAll(/headers\s*:\s*\{([\s\S]*?)\}/g)) {
        for (const prop of block[1].matchAll(/['"]([A-Za-z0-9-]+)['"]\s*:/g)) {
          const header = prop[1];
          if (!allowedHeaders.has(header.toLowerCase())) {
            missing.push(`${rel}: ${header}`);
          }
        }
      }
    }
  }
}

walk(frontendSrc);

if (missing.length > 0) {
  console.error('CORS contract mismatch! Frontend sends headers missing from GlobalCorsFilter.ALLOWED_HEADERS:');
  for (const item of missing) {
    console.error(`  - ${item}`);
  }
  process.exit(1);
}

console.log(`CORS contract OK (${allowedHeaders.size} allowed headers verified against frontend/src).`);
