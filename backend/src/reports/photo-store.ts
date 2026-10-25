import { randomUUID } from "node:crypto";
import { mkdir, readdir, readFile, rm, stat, writeFile } from "node:fs/promises";
import { fileURLToPath } from "node:url";
import { join } from "node:path";

const FILE_PATTERN = /^[0-9a-f-]{36}\.jpg$/;

/** Stores report photos as files, like the voice messages. */
export class ReportPhotoStore {
  constructor(
    readonly directory: string = process.env.REPORT_PHOTO_DIR ??
      fileURLToPath(new URL("../../uploads/reports/", import.meta.url))
  ) {}

  async save(jpeg: Buffer): Promise<string> {
    await mkdir(this.directory, { recursive: true });
    const file = `${randomUUID()}.jpg`;
    await writeFile(join(this.directory, file), jpeg);
    return file;
  }

  async read(file: string): Promise<Buffer> {
    if (!FILE_PATTERN.test(file)) throw new Error("Invalid photo file name");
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
