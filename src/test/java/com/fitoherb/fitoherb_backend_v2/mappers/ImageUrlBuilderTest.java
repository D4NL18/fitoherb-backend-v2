package com.fitoherb.fitoherb_backend_v2.mappers;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ImageUrlBuilderTest {

    @Test
    void buildCampaignUrlDevProfile() {
        ImageUrlBuilder builder = new ImageUrlBuilder();
        ReflectionTestUtils.setField(builder, "activeProfile", "dev");
        ReflectionTestUtils.setField(builder, "bucketName", "fitoherb-images-bucket");

        assertEquals("/uploads/campaigns/abc.jpg", builder.buildCampaignUrl("abc.jpg"));
        assertNull(builder.buildCampaignUrl(null));
        assertNull(builder.buildCampaignUrl("   "));
    }

    @Test
    void buildCampaignUrlProdProfile() {
        ImageUrlBuilder builder = new ImageUrlBuilder();
        ReflectionTestUtils.setField(builder, "activeProfile", "prod");
        ReflectionTestUtils.setField(builder, "bucketName", "fitoherb-images-bucket");

        assertEquals(
                "https://storage.googleapis.com/fitoherb-images-bucket/campaigns/abc.jpg",
                builder.buildCampaignUrl("abc.jpg")
        );
    }
}
