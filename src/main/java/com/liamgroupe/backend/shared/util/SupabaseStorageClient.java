package com.liamgroupe.backend.shared.util;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.liamgroupe.backend.shared.config.SupabaseLocalTest;
import com.liamgroupe.backend.shared.config.SupabaseProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Arrays;
import java.util.Map;

@Component
@EnableConfigurationProperties(SupabaseProperties.class)
public class SupabaseStorageClient {

    private static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;
    private static final byte[] JPEG_SIGNATURE = {(byte) 0xff, (byte) 0xd8, (byte) 0xff};
    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};
    private static final byte[] RIFF_SIGNATURE = {'R', 'I', 'F', 'F'};
    private static final byte[] WEBP_SIGNATURE = {'W', 'E', 'B', 'P'};
    private static final MediaType IMAGE_WEBP = MediaType.parseMediaType("image/webp");

    private final RestClient restClient;
    private final URI storageUri;

    public SupabaseStorageClient(RestClient.Builder builder, SupabaseProperties properties) {
        this(builder, properties, false);
    }

    @Autowired
    public SupabaseStorageClient(RestClient.Builder builder, SupabaseProperties properties, Environment environment) {
        this(builder, properties, SupabaseLocalTest.allowsHttp(environment, properties.url()));
    }

    private SupabaseStorageClient(RestClient.Builder builder, SupabaseProperties properties, boolean localTest) {
        URI projectUri = properties.url();
        if ((!localTest && !"https".equalsIgnoreCase(projectUri.getScheme())) || projectUri.getHost() == null
                || projectUri.getUserInfo() != null || projectUri.getQuery() != null || projectUri.getFragment() != null) {
            throw new IllegalArgumentException("SUPABASE_URL doit être une URL HTTPS de projet.");
        }
        this.storageUri = projectUri.resolve("/storage/v1");
        String serviceRoleKey = properties.serviceRoleKey();
        this.restClient = builder
                .defaultHeader("apikey", serviceRoleKey)
                .defaultHeaders(headers -> headers.setBearerAuth(serviceRoleKey))
                .build();
    }

    public String uploadFile(String bucket, String path, byte[] content) {
        MediaType mediaType = imageType(content);
        restClient.post()
                .uri(objectUri("object", bucket, path))
                .contentType(mediaType)
                .header("x-upsert", "false")
                .body(content)
                .retrieve()
                .toBodilessEntity();

        return objectUri("object/public", bucket, path).toASCIIString();
    }

    public void deleteFile(String bucket, String path) {
        restClient.delete()
                .uri(objectUri("object", bucket, path))
                .retrieve()
                .toBodilessEntity();
    }

    public String generateSignedUrl(String bucket, String path, int expiresIn) {
        if (expiresIn <= 0) {
            throw new IllegalArgumentException("La durée de validité doit être positive.");
        }
        URI endpoint = objectUri("object/sign", bucket, path);
        SignedUrlResponse response = restClient.post()
                .uri(endpoint)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new SignedUrlRequest(expiresIn))
                .retrieve()
                .body(SignedUrlResponse.class);

        String signedUrl = response == null ? null : response.signedUrl();
        int queryStart = signedUrl == null ? -1 : signedUrl.indexOf("?token=");
        if (queryStart < 0 || !signedUrl.startsWith("/object/sign/") || queryStart + 7 == signedUrl.length()) {
            throw new IllegalStateException("Supabase Storage n’a pas renvoyé de lien signé valide.");
        }
        return URI.create(endpoint.toASCIIString() + signedUrl.substring(queryStart)).toASCIIString();
    }

    public String createSignedUploadToken(String bucket, String path) {
        UploadUrlResponse response = restClient.post()
                .uri(objectUri("object/upload/sign", bucket, path))
                .contentType(MediaType.APPLICATION_JSON)
                .header("x-upsert", "false")
                .body(Map.of())
                .retrieve()
                .body(UploadUrlResponse.class);
        String url = response == null ? null : response.url();
        String token = url == null ? null : UriComponentsBuilder.fromUriString(url).build()
                .getQueryParams().getFirst("token");
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("Supabase Storage n’a pas renvoyé de jeton d’envoi valide.");
        }
        return token;
    }

    private URI objectUri(String route, String bucket, String path) {
        if (bucket == null || !bucket.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("Nom de bucket invalide.");
        }
        if (path == null || path.contains("\\")) {
            throw new IllegalArgumentException("Chemin Storage invalide.");
        }
        String[] segments = path.split("/", -1);
        if (Arrays.stream(segments).anyMatch(segment -> segment.isBlank() || segment.equals(".") || segment.equals(".."))) {
            throw new IllegalArgumentException("Chemin Storage invalide.");
        }
        return UriComponentsBuilder.fromUri(storageUri)
                .path("/" + route)
                .pathSegment(bucket)
                .pathSegment(segments)
                .build()
                .encode()
                .toUri();
    }

    private static MediaType imageType(byte[] content) {
        if (content == null || content.length == 0 || content.length > MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException("L’image doit contenir entre 1 octet et 5 Mo.");
        }
        if (matchesSignature(content, 0, JPEG_SIGNATURE)) {
            return MediaType.IMAGE_JPEG;
        }
        if (matchesSignature(content, 0, PNG_SIGNATURE)) {
            return MediaType.IMAGE_PNG;
        }
        if (matchesSignature(content, 0, RIFF_SIGNATURE) && matchesSignature(content, 8, WEBP_SIGNATURE)) {
            return IMAGE_WEBP;
        }
        throw new IllegalArgumentException("Le format d’image doit être JPEG, PNG ou WebP.");
    }

    private static boolean matchesSignature(byte[] content, int offset, byte[] signature) {
        return content.length >= offset + signature.length
                && Arrays.equals(content, offset, offset + signature.length, signature, 0, signature.length);
    }

    private record SignedUrlRequest(int expiresIn) {
    }

    private record SignedUrlResponse(@JsonProperty("signedURL") String signedUrl) {
    }

    private record UploadUrlResponse(String url) {
    }
}
