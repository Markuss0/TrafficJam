import assert from "node:assert/strict";
import { test } from "node:test";
import { stripJpegMetadata } from "./photo.js";
import { InvalidPhotoError } from "./types.js";

function segment(marker: number, payload: Buffer): Buffer {
  const header = Buffer.alloc(4);
  header[0] = 0xff;
  header[1] = marker;
  header.writeUInt16BE(payload.length + 2, 2);
  return Buffer.concat([header, payload]);
}

function startOfFrame(width: number, height: number): Buffer {
  const payload = Buffer.alloc(15);
  payload[0] = 8;
  payload.writeUInt16BE(height, 1);
  payload.writeUInt16BE(width, 3);
  return segment(0xc0, payload);
}

const jfif = segment(0xe0, Buffer.from("JFIF\0\x01\x01\0\0\x01\0\x01\0\0", "latin1"));
const exifWithGps = segment(0xe1, Buffer.from("Exif\0\0GPSLatitude=47.29", "latin1"));
const comment = segment(0xfe, Buffer.from("taken at home", "latin1"));
const scan = Buffer.concat([segment(0xda, Buffer.alloc(10)), Buffer.from([1, 2, 3, 0xff, 0x00, 4]), Buffer.from([0xff, 0xd9])]);

test("stripJpegMetadata removes EXIF and comments and keeps the image data", () => {
  const input = Buffer.concat([Buffer.from([0xff, 0xd8]), jfif, exifWithGps, comment, startOfFrame(1280, 960), scan]);
  const result = stripJpegMetadata(input);

  assert.equal(result.width, 1280);
  assert.equal(result.height, 960);
  assert.equal(result.data.includes(Buffer.from("GPSLatitude")), false);
  assert.equal(result.data.includes(Buffer.from("taken at home")), false);
  assert.equal(result.data.includes(Buffer.from("JFIF")), true);
  assert.deepEqual(result.data.subarray(-scan.length), scan);
});

test("stripJpegMetadata rejects files that are not JPEGs", () => {
  assert.throws(() => stripJpegMetadata(Buffer.from("PNG image")), InvalidPhotoError);
  assert.throws(() => stripJpegMetadata(Buffer.concat([Buffer.from([0xff, 0xd8]), jfif, scan])), InvalidPhotoError);
});
