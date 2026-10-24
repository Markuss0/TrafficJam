import { randomUUID } from "node:crypto";
import { mkdir, readdir, readFile, rm, stat, writeFile } from "node:fs/promises";
import { fileURLToPath } from "node:url";
import { join } from "node:path";

export const MAX_VOICE_BYTES = 1024 * 1024;
export const MAX_VOICE_DURATION_MS = 60_000;
export const VOICE_MESSAGE_LABEL = "🎤 Sprachnachricht";
const FILE_PATTERN = /^[0-9a-f-]{36}\.m4a$/;

/** Stores voice recordings as files; later this can move to object storage. */
export class VoiceStore {
  constructor(
    readonly directory: string = process.env.VOICE_UPLOAD_DIR ??
      fileURLToPath(new URL("../../uploads/voice/", import.meta.url))
  ) {}

  async save(audio: Buffer): Promise<string> {
    await mkdir(this.directory, { recursive: true });
    const file = `${randomUUID()}.m4a`;
    await writeFile(join(this.directory, file), audio);
    return file;
  }

  async read(file: string): Promise<Buffer> {
    if (!FILE_PATTERN.test(file)) throw new Error("Invalid voice file name");
    return readFile(join(this.directory, file));
  }

  async remove(file: string): Promise<void> {
    if (!FILE_PATTERN.test(file)) return;
    await rm(join(this.directory, file), { force: true });
  }

  /** Files older than `minimumAgeMs`, so a file that is just being stored is never swept. */
  async listOlderThan(minimumAgeMs: number): Promise<string[]> {
    let files: string[];
    try {
      files = (await readdir(this.directory)).filter((file) => FILE_PATTERN.test(file));
    } catch {
      return [];
    }
    const old: string[] = [];
    for (const file of files) {
      const info = await stat(join(this.directory, file)).catch(() => null);
      if (info && Date.now() - info.mtimeMs > minimumAgeMs) old.push(file);
    }
    return old;
  }
}
