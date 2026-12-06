package es.codeurjc.betsphere.unit.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import es.codeurjc.betsphere.controller.ImageRestController;
import es.codeurjc.betsphere.service.ImageStorageService;
import es.codeurjc.betsphere.service.UserService;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

class ImageReadControllerTest {
    private static final String KEY = "19474efa-39a7-3d0d-b2b4-db150aac6d26";
    private final ImageStorageService storage = mock(ImageStorageService.class);
    private final UserService users = mock(UserService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ImageRestController(storage, users, "images")).build();

    @Test
    void servesImageBytesWithTheirContentTypeWithoutLoadingAUser() throws Exception {
        when(storage.load(KEY)).thenReturn(new ImageStorageService.StoredImage(new byte[] {1, 2, 3}, "image/png"));
        mvc.perform(get("/api/v1/images/" + KEY)).andExpect(status().isOk())
                .andExpect(content().contentType("image/png")).andExpect(content().bytes(new byte[] {1, 2, 3}))
                .andExpect(header().string("Cache-Control", "no-cache"));
        verifyNoInteractions(users);
    }

    @Test
    void rejectsMalformedKeysWithoutContactingStorage() throws Exception {
        mvc.perform(get("/api/v1/images/not-an-image-key")).andExpect(status().isNotFound());
        verifyNoInteractions(storage, users);
    }

    @ParameterizedTest
    @MethodSource("missingImages")
    void returnsNotFoundDirectlyForMissingImages(SdkException failure) throws Exception {
        when(storage.load(KEY)).thenThrow(failure);
        mvc.perform(get("/api/v1/images/" + KEY)).andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }

    static Stream<SdkException> missingImages() {
        return Stream.of(NoSuchKeyException.builder().message("private storage details").build(),
                S3Exception.builder().statusCode(404).message("private storage details").build());
    }

    @ParameterizedTest
    @MethodSource("unavailableStorage")
    void returnsUnavailableWithoutErrorDispatchOrPrivateStorageDetails(SdkException failure) throws Exception {
        when(storage.load(KEY)).thenThrow(failure);
        mvc.perform(get("/api/v1/images/" + KEY)).andExpect(status().isServiceUnavailable())
                .andExpect(content().string(""));
        verifyNoInteractions(users);
    }

    static Stream<SdkException> unavailableStorage() {
        return Stream.of(SdkClientException.create("private storage connection details"),
                S3Exception.builder().statusCode(403).message("private credential details").build(),
                S3Exception.builder().statusCode(500).message("private server details").build());
    }
}
