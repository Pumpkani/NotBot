import { readFileSync, writeFileSync } from "node:fs";

const file = process.argv[2];
const report = process.env.REPORT ?? "";

const id = report.match(/^UUID: ([0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12})\s*$/m)?.[1];
if (!id) {
  console.error("The report has no valid account UUID.");
  process.exit(1);
}
const reason = report.match(/^Reason: (Failed \d{1,3} human checks in a day|Risk score of \d{1,3})\s*$/m)?.[1] ?? "Reported as a bot";

const list = JSON.parse(readFileSync(file, "utf8"));
if (list.accounts.some((account) => account.id === id)) {
  console.log("That account is already on the list.");
  process.exit(0);
}

const response = await fetch(`https://sessionserver.mojang.com/session/minecraft/profile/${id.replaceAll("-", "")}`);
if (response.status !== 200) {
  console.error(`Mojang doesn't know this account (status ${response.status}).`);
  process.exit(1);
}
const { name } = await response.json();

list.accounts.push({ id, name, reason, marked: new Date().toISOString().slice(0, 10) });
writeFileSync(file, JSON.stringify(list, null, 2) + "\n");
console.log(`Added ${name}.`);
