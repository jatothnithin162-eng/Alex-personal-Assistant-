import { readFileSync } from "node:fs";
import { Script } from "node:vm";

const html = readFileSync("index.html", "utf8");
const scripts = [...html.matchAll(/<script\b[^>]*>([\s\S]*?)<\/script>/gi)];
if (scripts.length === 0) throw new Error("No inline JavaScript found in index.html");

for (const [index, match] of scripts.entries()) {
  new Script(match[1], { filename: "index.html:inline-script-" + (index + 1) });
}

const declaredIds = new Set([...html.matchAll(/\bid=["']([^"']+)["']/g)].map(match => match[1]));
const referencedIds = new Set([...html.matchAll(/\$\(['"]([^'"]+)['"]\)/g)].map(match => match[1]));
const missingIds = [...referencedIds].filter(id => !declaredIds.has(id));
if (missingIds.length) throw new Error("JavaScript references missing HTML IDs: " + missingIds.join(", "));

console.log("Passed: parsed " + scripts.length + " inline script(s); checked " + referencedIds.size + " referenced HTML IDs.");
