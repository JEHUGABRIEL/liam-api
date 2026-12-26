package com.liamgroupe.backend.shared.util;

import com.liamgroupe.backend.shared.config.SupabaseProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SupabaseStorageClientTest {

    private static final String PROJECT_URL = "https://example.supabase.co";
    private static final String STORAGE_URL = PROJECT_URL + "/storage/v1";
    private static final String TEST_KEY = "storage-test-key";

    private MockRestServiceServer server;
    private SupabaseStorageClient storage;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        var properties = new SupabaseProperties(URI.create(PROJECT_URL),
                URI.create(PROJECT_URL + "/auth/v1/.well-known/jwks.json"), TEST_KEY);
        storage = new SupabaseStorageClient(builder, properties);
    }

    @ParameterizedTest
    @MethodSource("images")
    void uploadsAnImageWithItsDetectedTypeAndReturnsAnEncodedPublicUrl(byte[] image, String mediaType) {
        server.expect(requestTo(STORAGE_URL + "/object/pageant-photos/2026/photo%20finale"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer " + TEST_KEY))
                .andExpect(header("apikey", TEST_KEY))
                .andExpect(header("x-upsert", "false"))
                .andExpect(content().contentType(mediaType))
                .andExpect(content().bytes(image))
                .andRespond(withSuccess());

        assertThat(storage.uploadFile("pageant-photos", "2026/photo finale", image))
                .isEqualTo(STORAGE_URL + "/object/public/pageant-photos/2026/photo%20finale");
        server.verify();
    }

    @Test
    void rejectsUnsupportedAndOversizedImagesBeforeSendingARequest() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> storage.uploadFile("shop-images", "image.png", new byte[]{1, 2, 3}));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> storage.uploadFile("shop-images", "image.png", new byte[5 * 1024 * 1024 + 1]));
        server.verify();
    }

    @Test
    void propagatesUploadRejectionWithoutReturningAPublicUrl() {
        server.expect(requestTo(STORAGE_URL + "/object/shop-images/item.jpg"))
                .andRespond(withBadRequest());

        byte[] jpeg = {(byte) 0xff, (byte) 0xd8, (byte) 0xff};
        assertThatThrownBy(() -> storage.uploadFile("shop-images", "item.jpg", jpeg))
                .isInstanceOf(HttpClientErrorException.BadRequest.class);
        server.verify();
    }

    @Test
    void deletesTheRequestedObjectUsingTheBackendKey() {
        server.expect(requestTo(STORAGE_URL + "/object/shop-images/items/photo%20%C3%A9t%C3%A9.webp"))
                .andExpect(method(HttpMethod.DELETE))
                .andExpect(header("Authorization", "Bearer " + TEST_KEY))
                .andRespond(withSuccess());

        storage.deleteFile("shop-images", "items/photo été.webp");
        server.verify();
    }

    @Test
    void returnsTheSignedReadUrlWithTheRequestedLifetime() {
        String expected = STORAGE_URL + "/object/sign/pageant-photos/folder/photo.png";
        server.expect(requestTo(expected))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer " + TEST_KEY))
                .andExpect(content().json("{\"expiresIn\":120}"))
                .andRespond(withSuccess("""
                        {"signedURL":"/object/sign/pageant-photos/folder/photo.png?token=test-token"}
                        """, MediaType.APPLICATION_JSON));

        assertThat(storage.generateSignedUrl("pageant-photos", "folder/photo.png", 120))
                .isEqualTo(expected + "?token=test-token");
        server.verify();
    }

    @Test
    void returnsTheSignedUploadTokenForTheRequestedObject() {
        server.expect(requestTo(STORAGE_URL + "/object/upload/sign/pageant-photos/2/photo.webp"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer " + TEST_KEY))
                .andExpect(header("x-upsert", "false"))
                .andRespond(withSuccess("""
                        {"url":"/object/upload/sign/pageant-photos/2/photo.webp?token=upload-token"}
                        """, MediaType.APPLICATION_JSON));

        assertThat(storage.createSignedUploadToken("pageant-photos", "2/photo.webp"))
                .isEqualTo("upload-token");
        server.verify();
    }

    @Test
    void refusesAnInvalidObjectPathOrSignedUrlLifetime() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> storage.deleteFile("shop-images", "../pageant-photos/image.png"));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> storage.generateSignedUrl("shop-images", "image.png", 0));
        server.verify();
    }

    private static Stream<Arguments> images() {
        return Stream.of(
                Arguments.of(new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff}, "image/jpeg"),
                Arguments.of(new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10}, "image/png"),
                Arguments.of(new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'}, "image/webp"));
    }
}
