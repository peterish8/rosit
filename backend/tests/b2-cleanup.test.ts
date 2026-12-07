import { expect, test, vi } from "vitest";
import { nativeCleanupClient, purgeExactVersions, purgeVersionBatch } from "../worker/b2-cleanup";

const bucket = "1234567890abcdef12345678";
const key = `media/abcdefghijklmnop12345678/${"a".repeat(64)}`;

test("deletes every listed version of the exact key and never a longer matching prefix", async () => {
  const post = vi.fn(async (operation: string, body: Record<string, unknown>): Promise<unknown> => {
    if (operation === "b2_delete_file_version") return {};
    if (!body.startFileName) return { files: [{ fileName: key, fileId: "version-1" }], nextFileName: key, nextFileId: "version-2" };
    return { files: [{ fileName: key, fileId: "version-2" }, { fileName: `${key}extra`, fileId: "other" }], nextFileName: null, nextFileId: null };
  });
  expect(await purgeExactVersions(post, bucket, key)).toBe(2);
  expect(post.mock.calls.filter(([operation]) => operation === "b2_delete_file_version").map(([, body]) => body.fileId)).toEqual(["version-1", "version-2"]);
});

test("scheduled cleanup bounds work and resumes without touching other keys", async () => {
  const calls: Array<{ operation: string; body: Record<string, unknown> }> = [];
  const post = async (operation: string, body: Record<string, unknown>): Promise<unknown> => {
    calls.push({ operation, body });
    return operation === "b2_list_file_versions"
      ? { files: [{ fileName: key, fileId: "1" }, { fileName: key, fileId: "2" }], nextFileName: key, nextFileId: "3" }
      : {};
  };
  expect(await purgeVersionBatch(post, bucket, key)).toEqual({ deleted: 2, complete: false });
  expect(calls.map(x => x.operation)).toEqual(["b2_list_file_versions", "b2_delete_file_version", "b2_delete_file_version"]);
  expect(calls[0].body.maxFileCount).toBe(2);
  expect(calls.slice(1).every(x => x.body.fileName === key)).toBe(true);
  const malformed = vi.fn(async (): Promise<unknown> => ({ files: [], nextFileName: key, nextFileId: "again" }));
  await expect(purgeVersionBatch(malformed, bucket, key)).rejects.toThrow("Invalid version cursor");
  expect(malformed).toHaveBeenCalledTimes(1);
});

test("native cleanup client limits credentials to the expected B2 bucket and origin", async () => {
  const calls: string[] = [];
  const fetcher: typeof fetch = async (input, init) => {
    calls.push(String(input));
    expect(init?.redirect).toBe("error");
    if (calls.length === 1) return Response.json({ authorizationToken: "ephemeral-token", apiInfo: { storageApi: { apiUrl: "https://api005.backblazeb2.com", bucketId: bucket, bucketName: "private-bucket" } } });
    return Response.json({ code: "file_not_present" }, { status: 400 });
  };
  const client = await nativeCleanupClient({ B2_KEY_ID: "id", B2_APPLICATION_KEY: "secret", B2_BUCKET: "private-bucket" }, fetcher);
  expect(client.bucketId).toBe(bucket);
  await expect(client.post("b2_delete_file_version", { fileName: key, fileId: "gone" })).resolves.toMatchObject({ code: "file_not_present" });
  await expect(client.post("unexpected", {})).rejects.toThrow("Invalid storage operation");
  expect(calls).toHaveLength(2);
  const unsafe: typeof fetch = async () => Response.json({ authorizationToken: "token", apiInfo: { storageApi: { apiUrl: "https://example.com", bucketId: bucket, bucketName: "private-bucket" } } });
  await expect(nativeCleanupClient({ B2_KEY_ID: "id", B2_APPLICATION_KEY: "secret", B2_BUCKET: "private-bucket" }, unsafe)).rejects.toThrow("Invalid storage API origin");
});

test("never deletes on an invalid target, malformed listing, or unresolved pagination", async () => {
  const post = vi.fn(async (): Promise<unknown> => ({ files: [{ fileName: key, fileId: "id" }] }));
  await expect(purgeExactVersions(post, bucket, "media/../other")).rejects.toThrow("Invalid cleanup target");
  expect(post).not.toHaveBeenCalled();
  await expect(purgeExactVersions(post, bucket, key)).rejects.toThrow("Invalid version listing");
  expect(post).toHaveBeenCalledTimes(1);
  const looping = vi.fn(async (_operation: string, _body: Record<string, unknown>): Promise<unknown> => ({ files: [{ fileName: key, fileId: "id" }], nextFileName: key, nextFileId: "same" }));
  await expect(purgeExactVersions(looping, bucket, key)).rejects.toThrow("Invalid version cursor");
  expect(looping.mock.calls.every(([operation]) => operation === "b2_list_file_versions")).toBe(true);
  const failing = vi.fn(async (operation: string, body: Record<string, unknown>): Promise<unknown> => {
    if (body.startFileName) throw new Error("listing failed");
    return { files: [{ fileName: key, fileId: "id" }], nextFileName: key, nextFileId: "next" };
  });
  await expect(purgeExactVersions(failing, bucket, key)).rejects.toThrow("listing failed");
  expect(failing.mock.calls.every(([operation]) => operation === "b2_list_file_versions")).toBe(true);
});
