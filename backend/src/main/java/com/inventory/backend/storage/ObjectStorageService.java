package com.inventory.backend.storage;

import java.io.IOException;
import java.io.InputStream;

/**
 * Storage abstraction for business attachments (tax receipts, supplier documents,
 * product images, employee files).
 *
 * <p>Default development adapter is {@link LocalObjectStorageService}. For
 * multi-instance or ephemeral container deployments (e.g. Render, ECS, K8s),
 * configure an S3-compatible implementation (AWS S3, MinIO, Cloudflare R2)
 * backed by private buckets and signed URLs.
 */
public interface ObjectStorageService {

    /** Stores content under a validated, tenant-scoped relative key and returns the storage URI/path. */
    String store(String namespace, String originalFilename, InputStream content) throws IOException;

    /** Deletes a previously stored object if it exists. */
    void deleteIfExists(String storageLocation);
}
