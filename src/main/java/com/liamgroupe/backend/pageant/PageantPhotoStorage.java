package com.liamgroupe.backend.pageant;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.liamgroupe.backend.shared.util.SupabaseStorageClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.net.URI;
import java.time.Duration;

interface PageantPhotoStorage {
    String BUCKET = "pageant-photos";

    UploadPermit permit(String path, String contentType, long size);

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record UploadPermit(String path, String token, String uploadUrl, String photoUrl) { }

    @Configuration(proxyBeanMethods = false)
    class Providers {
        @Bean
        @Profile("!neon-poc | prod")
        PageantPhotoStorage supabasePhotoStorage(SupabaseStorageClient storage) {
            return (path, contentType, size) ->
                    new UploadPermit(path, storage.createSignedUploadToken(BUCKET, path), null, null);
        }

        @Bean(destroyMethod = "close")
        @Profile("neon-poc & !prod")
        S3Presigner neonPresigner(@Value("${liam.neon.storage-url}") URI endpoint,
                @Value("${liam.neon.storage-region}") String region,
                @Value("${liam.neon.storage-key}") String key, @Value("${liam.neon.storage-secret}") String secret) {
            return S3Presigner.builder().endpointOverride(endpoint).region(Region.of(region))
                    .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(key, secret)))
                    .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true)
                            .checksumValidationEnabled(false).build())
                    .build();
        }

        @Bean
        @Profile("neon-poc & !prod")
        PageantPhotoStorage neonPhotoStorage(S3Presigner presigner, @Value("${liam.neon.storage-url}") URI endpoint) {
            return (path, contentType, size) -> {
                var put = PutObjectRequest.builder().bucket(BUCKET).key(path).contentType(contentType)
                        .contentLength(size).build();
                var signed = presigner.presignPutObject(PutObjectPresignRequest.builder()
                        .putObjectRequest(put).signatureDuration(Duration.ofMinutes(5)).build());
                return new UploadPermit(path, null, signed.url().toString(), endpoint.resolve("/" + BUCKET + "/" + path).toString());
            };
        }
    }
}
