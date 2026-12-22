// Turns the shared password into the "rounds:salt:hash" that Convex keeps in SHARED_PASSWORD.
// Run it yourself in a terminal: node scripts/shared-password.mjs
// The password is not shown, saved or sent anywhere. Only the line it prints goes to Convex.
import { pbkdf2Sync, randomBytes } from "node:crypto";

if (!process.stdin.isTTY) { console.error("Run this in a terminal, so the password is not left in a file or in history."); process.exit(1); }

const ask = text => new Promise(resolve => {
  let typed = "";
  process.stdout.write(text);
  process.stdin.setRawMode(true); process.stdin.resume(); process.stdin.setEncoding("utf8");
  const read = keys => {
    for (const key of keys) {
      if (key === "\u0003") { process.stdin.setRawMode(false); process.stdout.write("\n"); process.exit(1); }
      if (key === "\r" || key === "\n") {
        process.stdin.setRawMode(false); process.stdin.pause(); process.stdin.off("data", read); process.stdout.write("\n");
        return resolve(typed);
      }
      typed = key === "\u007f" || key === "\b" ? typed.slice(0, -1) : typed + key;
    }
  };
  process.stdin.on("data", read);
});

const password = await ask("New shared password (12 characters or more): ");
if (password.length < 12 || password.length > 200) { console.error("Use 12 to 200 characters."); process.exit(1); }
if (await ask("Once more: ") !== password) { console.error("Those were not the same. Nothing was made."); process.exit(1); }
const rounds = 600_000;
const salt = randomBytes(16).toString("hex");
console.log(`\nSHARED_PASSWORD value:\n${rounds}:${salt}:${pbkdf2Sync(password, salt, rounds, 32, "sha256").toString("hex")}`);
