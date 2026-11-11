// Fetches Maven artifacts into ./.local-maven when Gradle itself cannot download them on this PC
// (the antivirus scans HTTPS with its own certificate, which Java does not trust; curl uses the
// Windows certificate store and works). Only official repositories; every file is checked
// against the repository's SHA-1 checksum.
//
// Usage: node tools/fetch-maven.cjs group:artifact:version [...]
//        node tools/fetch-maven.cjs --from-gradle   (reads unresolved modules from a Gradle run)
const { execFileSync, spawnSync } = require("child_process");
const crypto = require("crypto");
const fs = require("fs");
const path = require("path");

const ROOT = path.join(__dirname, "..");
const LOCAL = path.join(ROOT, ".local-maven");
const REPOS = [
  "https://dl.google.com/dl/android/maven2",
  "https://repo1.maven.org/maven2",
  "https://jitpack.io"
];

function curl(url) {
  const result = spawnSync("curl", ["-sfL", "--max-time", "120", url], { maxBuffer: 512 * 1024 * 1024 });
  return result.status === 0 ? result.stdout : null;
}

function sha1(data) {
  return crypto.createHash("sha1").update(data).digest("hex");
}

/** Downloads one file with its checksum; false if the repository does not have it. */
function fetchFile(repo, relative) {
  const target = path.join(LOCAL, relative);
  if (fs.existsSync(target)) return true;
  const data = curl(`${repo}/${relative}`);
  if (!data) return false;
  const expected = curl(`${repo}/${relative}.sha1`)?.toString().trim().split(/\s+/)[0];
  if (!expected) throw new Error(`No checksum for ${repo}/${relative}`);
  if (sha1(data) !== expected.toLowerCase()) throw new Error(`Checksum mismatch for ${repo}/${relative}`);
  fs.mkdirSync(path.dirname(target), { recursive: true });
  fs.writeFileSync(target, data);
  fs.writeFileSync(`${target}.sha1`, expected);
  return true;
}

const fetchedPoms = new Set();

function fetchModule(coordinate) {
  const [group, artifact, version] = coordinate.split(":");
  if (!group || !artifact || !version) throw new Error(`Bad coordinate ${coordinate}`);
  const dir = `${group.replace(/\./g, "/")}/${artifact}/${version}`;
  const base = `${dir}/${artifact}-${version}`;
  for (const repo of REPOS) {
    if (!fetchFile(repo, `${base}.pom`)) continue;
    fetchFile(repo, `${base}.module`);
    const pom = fs.readFileSync(path.join(LOCAL, `${base}.pom`), "utf8");
    // Parent POMs and imported BOMs are needed to read the POM.
    const parent = pom.match(/<parent>[\s\S]*?<\/parent>/)?.[0];
    if (parent) {
      const tag = (name) => parent.match(new RegExp(`<${name}>\\s*([^<\\s]+)\\s*</${name}>`))?.[1];
      const coordinateOfParent = `${tag("groupId")}:${tag("artifactId")}:${tag("version")}`;
      if (!fetchedPoms.has(coordinateOfParent)) { fetchedPoms.add(coordinateOfParent); fetchModule(coordinateOfParent); }
    }
    for (const block of pom.matchAll(/<dependency>((?:(?!<\/dependency>)[\s\S])*<scope>\s*import\s*<\/scope>[\s\S]*?)<\/dependency>/g)) {
      const tag = (name) => block[1].match(new RegExp(`<${name}>\\s*([^<\\s]+)\\s*</${name}>`))?.[1];
      const version = tag("version")?.replace(/\$\{([^}]+)\}/g, (_, name) =>
        name === "project.version" || name === "project.parent.version" || name === "version"
          ? coordinate.split(":")[2]
          : pom.match(new RegExp(`<${name.replace(/\./g, "\\.")}>\\s*([^<\\s]+)\\s*</`))?.[1] ?? `\${${name}}`);
      if (version && !version.includes("$")) {
        const coordinateOfBom = `${tag("groupId")}:${tag("artifactId")}:${version}`;
        if (!fetchedPoms.has(coordinateOfBom)) { fetchedPoms.add(coordinateOfBom); fetchModule(coordinateOfBom); }
      }
    }
    const packaging = pom.match(/<packaging>([^<]+)<\/packaging>/)?.[1] ?? "jar";
    const moduleFile = path.join(LOCAL, `${base}.module`);
    const files = new Set();
    if (fs.existsSync(moduleFile)) {
      const meta = JSON.parse(fs.readFileSync(moduleFile, "utf8"));
      for (const variant of meta.variants ?? []) for (const file of variant.files ?? []) files.add(`${dir}/${file.url}`);
    } else if (packaging !== "pom") {
      files.add(`${base}.${packaging === "bundle" ? "jar" : packaging}`);
    }
    for (const file of files) {
      if (!fetchFile(repo, file)) console.warn(`  missing ${file} in ${repo}`);
    }
    // Some libraries (e.g. JNA) also publish an Android .aar next to the jar; others ask for it by <type>aar</type>.
    if (packaging === "jar") fetchFile(repo, `${base}.aar`);
    console.log(`fetched ${coordinate} from ${repo}`);
    return;
  }
  throw new Error(`${coordinate} not found in any repository`);
}

function unresolvedFromGradle() {
  const gradle = path.join(ROOT, process.platform === "win32" ? "gradlew.bat" : "gradlew");
  const run = spawnSync(gradle, [":app:dependencies", "--configuration", "debugRuntimeClasspath", "--offline", "--no-daemon", "-q"],
    { cwd: ROOT, encoding: "utf8", shell: process.platform === "win32", maxBuffer: 64 * 1024 * 1024 });
  const text = `${run.stdout}\n${run.stderr}`;
  const found = new Set();
  for (const match of text.matchAll(/([\w.-]+:[\w.-]+:[\w.+-]+) FAILED/g)) found.add(match[1]);
  for (const match of text.matchAll(/No cached version of ([\w.-]+:[\w.-]+:[\w.+-]+) available/g)) found.add(match[1]);
  return [...found];
}

const args = process.argv.slice(2);
if (args[0] === "--from-gradle") {
  for (let round = 1; round <= 30; round++) {
    const missing = unresolvedFromGradle();
    if (missing.length === 0) {
      console.log("All dependencies resolved.");
      process.exit(0);
    }
    console.log(`Round ${round}: ${missing.length} missing`);
    for (const coordinate of missing) fetchModule(coordinate);
  }
  console.error("Still unresolved after 30 rounds");
  process.exit(1);
} else {
  for (const coordinate of args) fetchModule(coordinate);
}
void execFileSync;
