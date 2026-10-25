import { InvalidPhotoError } from "./types.js";

export const MAX_PHOTO_BYTES = 2 * 1024 * 1024;
export const MAX_PHOTO_EDGE_PIXELS = 1280;

/**
 * Removes metadata (EXIF incl. GPS, XMP, ICC, comments) from a JPEG by dropping the APP1–APP13,
 * APP15 and COM segments. The pixels are not touched; the app already scales photos to at most
 * 1280 px, which the server only checks (no image library needed).
 */
export function stripJpegMetadata(input: Buffer): { data: Buffer; width: number; height: number } {
  if (input.length < 4 || input[0] !== 0xff || input[1] !== 0xd8) throw new InvalidPhotoError("Not a JPEG");
  const kept: Buffer[] = [input.subarray(0, 2)];
  let width = 0;
  let height = 0;
  let offset = 2;
  while (offset < input.length) {
    if (input[offset] !== 0xff) throw new InvalidPhotoError("Broken JPEG segment");
    let marker = input[offset + 1];
    while (marker === 0xff) marker = input[++offset + 1];
    if (marker === undefined) break;
    if (marker === 0xd9) {
      kept.push(input.subarray(offset, offset + 2));
      break;
    }
    if (marker === 0x01 || (marker >= 0xd0 && marker <= 0xd7)) {
      kept.push(input.subarray(offset, offset + 2));
      offset += 2;
      continue;
    }
    if (offset + 4 > input.length) throw new InvalidPhotoError("Truncated JPEG");
    const length = input.readUInt16BE(offset + 2);
    const end = offset + 2 + length;
    if (length < 2 || end > input.length) throw new InvalidPhotoError("Truncated JPEG");
    if (marker === 0xda) {
      // Start of scan: the compressed image data follows up to the end of the file.
      kept.push(input.subarray(offset));
      break;
    }
    const isStartOfFrame = marker >= 0xc0 && marker <= 0xcf && marker !== 0xc4 && marker !== 0xc8 && marker !== 0xcc;
    if (isStartOfFrame && length >= 7) {
      height = input.readUInt16BE(offset + 5);
      width = input.readUInt16BE(offset + 7);
    }
    const isMetadata = (marker >= 0xe1 && marker <= 0xed) || marker === 0xef || marker === 0xfe;
    if (!isMetadata) kept.push(input.subarray(offset, end));
    offset = end;
  }
  if (width === 0 || height === 0) throw new InvalidPhotoError("JPEG without image size");
  return { data: Buffer.concat(kept), width, height };
}
