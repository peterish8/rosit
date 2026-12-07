/** Backblaze Native API operations used only after an upload is safely retired. */
type NativePost = (operation: string, body: Record<string, unknown>) => Promise<unknown>;
type Version = { fileName: string; fileId: string };
type VersionPage = { files: Version[]; nextFileName: string | null; nextFileId: string | null };

/** Authorize the native API and bind it to the configured private bucket. */
export async function nativeCleanupClient(env: { B2_KEY_ID: string; B2_APPLICATION_KEY: string; B2_BUCKET: string }, fetcher: typeof fetch = fetch): Promise<{ bucketId: string; post: NativePost }> {
  if (!env.B2_KEY_ID || !env.B2_APPLICATION_KEY || !/^[a-z0-9-]{6,50}$/.test(env.B2_BUCKET)) throw new Error("Invalid cleanup configuration");
  let auth: Response;
  try {
    auth = await fetcher("https://api.backblazeb2.com/b2api/v3/b2_authorize_account", {
      headers: { Authorization: `Basic ${btoa(`${env.B2_KEY_ID}:${env.B2_APPLICATION_KEY}`)}` }, redirect: "error", signal: AbortSignal.timeout(30000),
    });
  } catch { throw new Error("Storage authorization failed"); }
  if (!auth.ok) throw new Error("Storage authorization failed");
  let result: { authorizationToken?: unknown; apiInfo?: { storageApi?: { apiUrl?: unknown; bucketId?: unknown; bucketName?: unknown } } };
  try { result = await auth.json() as typeof result; }
  catch { throw new Error("Unexpected storage authorization"); }
  const storage = result.apiInfo?.storageApi;
  if (typeof result.authorizationToken !== "string" || !result.authorizationToken || typeof storage?.apiUrl !== "string" || typeof storage.bucketId !== "string" || !/^[A-Za-z0-9]{10,128}$/.test(storage.bucketId) || storage.bucketName !== env.B2_BUCKET) throw new Error("Unexpected storage authorization");
  const base = new URL(storage.apiUrl);
  if (base.protocol !== "https:" || !/^api[0-9]+\.backblazeb2\.com$/.test(base.hostname) || base.port || base.username || base.password || base.pathname !== "/" || base.search || base.hash) throw new Error("Invalid storage API origin");
  const token = result.authorizationToken;
  const post: NativePost = async (operation, body) => {
    if (operation !== "b2_list_file_versions" && operation !== "b2_delete_file_version") throw new Error("Invalid storage operation");
    let response: Response;
    try {
      response = await fetcher(`${base.origin}/b2api/v3/${operation}`, {
        method: "POST", headers: { Authorization: token, "Content-Type": "application/json" }, body: JSON.stringify(body), redirect: "error", signal: AbortSignal.timeout(30000),
      });
    } catch { throw new Error("Storage cleanup request failed"); }
    let value: { code?: unknown };
    try { value = await response.json() as typeof value; }
    catch { throw new Error("Invalid storage cleanup response"); }
    // A partial prior attempt may already have removed this version.
    if (!response.ok && !(operation === "b2_delete_file_version" && response.status === 400 && value.code === "file_not_present")) throw new Error("Storage cleanup request failed");
    return value;
  };
  return { bucketId: storage.bucketId, post };
}

/**
 * Permanently deletes versions of one exact content-addressed key. This helper
 * does not decide whether deletion is safe; callers must first prevent new
 * reads/writes and wait for in-flight uploads. A truncated or malformed listing
 * fails closed before deleting any version.
 */
export async function purgeExactVersions(post: NativePost, bucketId: string, key: string): Promise<number> {
  if (!/^[A-Za-z0-9]{10,128}$/.test(bucketId) || !/^media\/[A-Za-z0-9]{16,128}\/[a-f0-9]{64}$/.test(key)) throw new Error("Invalid cleanup target");
  const versions: Version[] = [];
  let startFileName: string | undefined;
  let startFileId: string | undefined;
  for (let page = 0; page < 10; page++) {
    const response = await post("b2_list_file_versions", { bucketId, prefix: key, maxFileCount: 100, ...(startFileName ? { startFileName, startFileId } : {}) }) as Partial<VersionPage>;
    if (!Array.isArray(response?.files) || !(typeof response.nextFileName === "string" || response.nextFileName === null) || !(typeof response.nextFileId === "string" || response.nextFileId === null)) throw new Error("Invalid version listing");
    for (const file of response.files) {
      if (!file || typeof file.fileName !== "string") throw new Error("Invalid version listing");
      if (file.fileName !== key) continue; // The API prefix can also match longer keys.
      if (typeof file.fileId !== "string" || !file.fileId || file.fileId.length > 512) throw new Error("Invalid file version");
      versions.push(file);
    }
    if (response.nextFileName === null && response.nextFileId !== null) throw new Error("Invalid version cursor");
    if (!response.nextFileName || response.nextFileName !== key) {
      for (const version of versions) await post("b2_delete_file_version", { fileName: key, fileId: version.fileId });
      return versions.length;
    }
    if (typeof response.nextFileId !== "string" || !response.nextFileId || (response.nextFileName === startFileName && response.nextFileId === startFileId)) throw new Error("Invalid version cursor");
    startFileName = response.nextFileName;
    startFileId = response.nextFileId;
  }
  throw new Error("Too many versions to clean safely");
}

/** Delete at most two exact versions, so scheduled work stays within subrequest limits. */
export async function purgeVersionBatch(post: NativePost, bucketId: string, key: string): Promise<{ deleted: number; complete: boolean }> {
  if (!/^[A-Za-z0-9]{10,128}$/.test(bucketId) || !/^media\/[A-Za-z0-9]{16,128}\/[a-f0-9]{64}$/.test(key)) throw new Error("Invalid cleanup target");
  const result = await post("b2_list_file_versions", { bucketId, prefix: key, maxFileCount: 2 }) as Partial<VersionPage>;
  if (!Array.isArray(result?.files) || result.files.length > 2 || !(typeof result.nextFileName === "string" || result.nextFileName === null) || !(typeof result.nextFileId === "string" || result.nextFileId === null)) throw new Error("Invalid version listing");
  if (result.nextFileName === null && result.nextFileId !== null) throw new Error("Invalid version cursor");
  if (result.nextFileName === key && !result.nextFileId) throw new Error("Invalid version cursor");
  const versions = result.files.filter(file => {
    if (!file || typeof file.fileName !== "string") throw new Error("Invalid version listing");
    if (file.fileName !== key) return false;
    if (typeof file.fileId !== "string" || !file.fileId || file.fileId.length > 512) throw new Error("Invalid file version");
    return true;
  });
  // A listing that claims another page of this exact key must make progress.
  if (result.nextFileName === key && versions.length === 0) throw new Error("Invalid version cursor");
  for (const version of versions) await post("b2_delete_file_version", { fileName: key, fileId: version.fileId });
  return { deleted: versions.length, complete: result.nextFileName !== key };
}
