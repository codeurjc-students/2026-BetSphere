package es.codeurjc.betsphere.unit.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import es.codeurjc.betsphere.service.ImageStorageService.StoredImage;

class StoredImageTest {

    @Test
    void equalityAndHashCodeUseImageContentsAndMediaType() {
        StoredImage original = new StoredImage(new byte[] {1, 2}, "image/png");
        StoredImage copy = new StoredImage(new byte[] {1, 2}, "image/png");

        assertThat(original).isEqualTo(copy);
        assertThat(original.hashCode()).isEqualTo(copy.hashCode());
        assertThat(original).isNotEqualTo(new StoredImage(new byte[] {1, 3}, "image/png"));
        assertThat(original).isNotEqualTo(new StoredImage(new byte[] {1, 2}, "image/jpeg"));
        assertThat(original).isNotEqualTo("image/png");
    }

    @Test
    void diagnosticTextReportsSizeAndMediaType() {
        StoredImage image = new StoredImage(new byte[] {10, 20, 30}, "image/png");
        StoredImage imageWithoutBytes = new StoredImage(null, "image/png");

        assertThat(image.toString()).contains("byteCount=3", "contentType=image/png");
        assertThat(imageWithoutBytes.toString()).contains("byteCount=0");
    }
}
