// Admin tasks for the EngMate Firebase project, run with a service account key kept OUTSIDE the repo.
//
//   cd scripts/admin && npm install
//   node firebase-admin.mjs <key.json> rules                  publish ../../firestore.rules
//   node firebase-admin.mjs <key.json> set-admin <email>      grant the "admin" claim (SRS FR14)
//   node firebase-admin.mjs <key.json> remove-admin <email>   take it away
//   node firebase-admin.mjs <key.json> who <email>            show the account's claims
//
// Get the key in Firebase Console → Project settings → Service accounts → Generate new private key.
// A user sees an admin change after signing in again.
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, resolve } from 'node:path';
import { initializeApp, cert } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { getSecurityRules } from 'firebase-admin/security-rules';

const [keyPath, command, email] = process.argv.slice(2);
const usage = 'Usage: node firebase-admin.mjs <key.json> rules | set-admin <email> | remove-admin <email> | who <email>';
if (!keyPath || !command) { console.error(usage); process.exit(2); }

const key = JSON.parse(readFileSync(keyPath, 'utf8'));
initializeApp({ credential: cert(key), projectId: key.project_id });
console.log(`Project: ${key.project_id}`);

async function claims(email, change) {
  if (!email) { console.error(usage); process.exit(2); }
  const auth = getAuth();
  const user = await auth.getUserByEmail(email);
  const current = { ...(user.customClaims ?? {}) };
  if (change) {
    const next = change(current);
    await auth.setCustomUserClaims(user.uid, Object.keys(next).length ? next : null);
    console.log(`${email}: admin=${next.admin === true}. Sign out and in again in the app to see it.`);
  } else {
    console.log(`${email} (${user.uid}) claims:`, current);
  }
}

switch (command) {
  case 'rules': {
    const path = resolve(dirname(fileURLToPath(import.meta.url)), '../../firestore.rules');
    const ruleset = await getSecurityRules().releaseFirestoreRulesetFromSource(readFileSync(path, 'utf8'));
    console.log(`Published Firestore rules ${ruleset.name}`);
    break;
  }
  case 'set-admin': await claims(email, (c) => ({ ...c, admin: true })); break;
  case 'remove-admin': await claims(email, ({ admin, ...rest }) => rest); break;
  case 'who': await claims(email); break;
  default: console.error(usage); process.exit(2);
}
