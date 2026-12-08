/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.domain.service;

import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import so.plane.common.security.AttachmentMimePolicy;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/**
 * Generates S3 / MinIO presigned upload and download URLs while enforcing Plane's
 * INLINE_SAFE_MIME_TYPES policy.
 */
@Service
public class S3AssetService {

    private final String endpointUrl;
    private final String bucketName;
    private final String region;
    private final String accessKeyId;
    private final String secretAccessKey;
    private final long signedUrlExpirationSeconds;
    private final long fileSizeLimit;

    public S3AssetService(
            @Value("${plane.storage.endpoint-url:http://localhost:9000}") String endpointUrl,
            @Value("${plane.storage.bucket-name:uploads}") String bucketName,
            @Value("${plane.storage.region:us-east-1}") String region,
            @Value("${plane.storage.access-key-id:}") String accessKeyId,
            @Value("${plane.storage.secret-access-key:}") String secretAccessKey,
            @Value("${plane.storage.signed-url-expiration:3600}") long signedUrlExpirationSeconds,
            @Value("${plane.storage.file-size-limit:5242880}") long fileSizeLimit) {
        this.endpointUrl = endpointUrl;
        this.bucketName = bucketName;
        this.region = (region == null || region.isBlank()) ? "us-east-1" : region;
        this.accessKeyId = accessKeyId;
        this.secretAccessKey = secretAccessKey;
        this.signedUrlExpirationSeconds = signedUrlExpirationSeconds;
        this.fileSizeLimit = fileSizeLimit;
    }

    public long getFileSizeLimit() {
        return fileSizeLimit;
    }

    public String getBucketName() {
        return bucketName;
    }

    public String presignUploadUrl(String objectKey, String contentType) {
        try (S3Presigner presigner = buildPresigner()) {
            PutObjectRequest putRequest =
                    PutObjectRequest.builder()
                            .bucket(bucketName)
                            .key(objectKey)
                            .contentType(
                                    contentType != null && !contentType.isBlank()
                                            ? contentType
                                            : "application/octet-stream")
                            .build();
            PutObjectPresignRequest presignRequest =
                    PutObjectPresignRequest.builder()
                            .signatureDuration(Duration.ofSeconds(signedUrlExpirationSeconds))
                            .putObjectRequest(putRequest)
                            .build();
            return presigner.presignPutObject(presignRequest).url().toString();
        }
    }

    public String presignDownloadUrl(
            String objectKey, String mimeType, String filename, boolean inlineRequested) {
        String dispositionType =
                AttachmentMimePolicy.contentDispositionFor(mimeType, inlineRequested);
        String safeName =
                (filename == null || filename.isBlank())
                        ? "download"
                        : filename.replace("\"", "").replace("\r", "").replace("\n", "");
        String disposition = dispositionType + "; filename=\"" + safeName + "\"";

        try (S3Presigner presigner = buildPresigner()) {
            GetObjectRequest getRequest =
                    GetObjectRequest.builder()
                            .bucket(bucketName)
                            .key(objectKey)
                            .responseContentDisposition(disposition)
                            .responseContentType(
                                    mimeType != null && !mimeType.isBlank()
                                            ? mimeType
                                            : "application/octet-stream")
                            .build();
            GetObjectPresignRequest presignRequest =
                    GetObjectPresignRequest.builder()
                            .signatureDuration(Duration.ofSeconds(signedUrlExpirationSeconds))
                            .getObjectRequest(getRequest)
                            .build();
            return presigner.presignGetObject(presignRequest).url().toString();
        }
    }

    private S3Presigner buildPresigner() {
        S3Presigner.Builder builder =
                S3Presigner.builder()
                        .region(Region.of(region))
                        .serviceConfiguration(
                                S3Configuration.builder().pathStyleAccessEnabled(true).build());
        if (endpointUrl != null && !endpointUrl.isBlank()) {
            builder.endpointOverride(URI.create(endpointUrl));
        }
        String key = (accessKeyId == null || accessKeyId.isBlank()) ? "minioadmin" : accessKeyId;
        String secret =
                (secretAccessKey == null || secretAccessKey.isBlank())
                        ? "minioadmin"
                        : secretAccessKey;
        builder.credentialsProvider(
                StaticCredentialsProvider.create(AwsBasicCredentials.create(key, secret)));
        return builder.build();
    }
}
