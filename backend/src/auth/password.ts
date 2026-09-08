import { randomBytes, scrypt, timingSafeEqual } from "node:crypto";

const KEY_LENGTH = 64;
const COST = 16_384;
const BLOCK_SIZE = 8;
const PARALLELIZATION = 1;
const MAX_MEMORY = 32 * 1024 * 1024;

function deriveKey(password: string, salt: Buffer, cost: number, blockSize: number, parallelization: number): Promise<Buffer> {
  return new Promise((resolve, reject) => {
    scrypt(
      password,
      salt,
      KEY_LENGTH,
      { N: cost, r: blockSize, p: parallelization, maxmem: MAX_MEMORY },
      (error, key) => error ? reject(error) : resolve(key)
    );
  });
}

export async function hashPassword(password: string): Promise<string> {
  const salt = randomBytes(16);
  const key = await deriveKey(password, salt, COST, BLOCK_SIZE, PARALLELIZATION);
  return `scrypt$v1$${COST}$${BLOCK_SIZE}$${PARALLELIZATION}$${salt.toString("hex")}$${key.toString("hex")}`;
}

export async function verifyPassword(password: string, encodedHash: string): Promise<boolean> {
  const [algorithm, version, costValue, blockSizeValue, parallelizationValue, saltValue, hashValue] = encodedHash.split("$");
  if (algorithm !== "scrypt" || version !== "v1" || !costValue || !blockSizeValue ||
      !parallelizationValue || !saltValue || !hashValue) return false;

  const expected = Buffer.from(hashValue, "hex");
  if (expected.length !== KEY_LENGTH) return false;

  try {
    const actual = await deriveKey(
      password,
      Buffer.from(saltValue, "hex"),
      Number.parseInt(costValue, 10),
      Number.parseInt(blockSizeValue, 10),
      Number.parseInt(parallelizationValue, 10)
    );
    return timingSafeEqual(actual, expected);
  } catch {
    return false;
  }
}
