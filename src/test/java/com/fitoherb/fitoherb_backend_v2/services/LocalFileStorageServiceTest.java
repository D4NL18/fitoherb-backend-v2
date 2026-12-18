package com.fitoherb.fitoherb_backend_v2.services;

import com.fitoherb.fitoherb_backend_v2.exceptions.FileStorageException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class LocalFileStorageServiceTest {

    private LocalFileStorageService fileStorageService;

    @TempDir
    Path tempDir;

    private String supplierPath;
    private String categoryPath;
    private String productPath;
    private String campaignPath;

    @BeforeEach
    void setup() throws Exception {
        fileStorageService = new LocalFileStorageService();
        ReflectionTestUtils.setField(fileStorageService, "storagePath", tempDir.toString());
        
        // Use reflection to call private init()
        java.lang.reflect.Method initMethod = LocalFileStorageService.class.getDeclaredMethod("init");
        initMethod.setAccessible(true);
        initMethod.invoke(fileStorageService);

        supplierPath = tempDir.resolve("suppliers").toString();
        categoryPath = tempDir.resolve("categories").toString();
        productPath = tempDir.resolve("products").toString();
        campaignPath = tempDir.resolve("campaigns").toString();
    }

    private byte[] getValidImageBytes() {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_RGB);
        try (java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream()) {
            javax.imageio.ImageIO.write(img, "jpg", baos);
            return baos.toByteArray();
        } catch (IOException e) {
            return new byte[0];
        }
    }

    @Nested
    @DisplayName("Testes de Armazenamento")
    class StorageTests {

        @Test
        void storeSupplierImageSuccess() {
            MockMultipartFile file = new MockMultipartFile("file", "image.jpg", "image/jpeg", getValidImageBytes());

            String fileName = fileStorageService.storeSupplierImage(file);

            assertNotNull(fileName);
            assertTrue(fileName.endsWith(".jpg"));
            assertTrue(Files.exists(Path.of(supplierPath).resolve(fileName)));
        }

        @Test
        void storeCategoryImageSuccess() {
            MockMultipartFile file = new MockMultipartFile("file", "icon.png", "image/png", getValidImageBytes());

            String fileName = fileStorageService.storeCategoryImage(file);

            assertNotNull(fileName);
            assertTrue(fileName.endsWith(".png"));
            assertTrue(Files.exists(Path.of(categoryPath).resolve(fileName)));
        }

        @Test
        void storeProductImageSuccess() {
            MockMultipartFile file = new MockMultipartFile("file", "product.webp", "image/webp", "content".getBytes());

            String fileName = fileStorageService.storeProductImage(file);

            assertNotNull(fileName);
            assertTrue(fileName.endsWith(".webp"));
            assertTrue(Files.exists(Path.of(productPath).resolve(fileName)));
        }

        @Test
        void storeCampaignImageSuccess() {
            MockMultipartFile file = new MockMultipartFile("file", "campaign.jpg", "image/jpeg", getValidImageBytes());

            String fileName = fileStorageService.storeCampaignImage(file);

            assertNotNull(fileName);
            assertTrue(fileName.endsWith(".jpg"));
            assertTrue(Files.exists(Path.of(campaignPath).resolve(fileName)));
        }

        @Test
        void storeFileEmptyError() {
            MockMultipartFile file = new MockMultipartFile("file", "", "text/plain", new byte[0]);
            assertThrows(FileStorageException.class, () -> fileStorageService.storeProductImage(file));
        }
    }

    @Nested
    @DisplayName("Testes de Deleção")
    class DeletionTests {

        @Test
        void deleteSupplierImageSuccess() throws IOException {
            Path filePath = Files.createDirectories(Path.of(supplierPath)).resolve("test-image.jpg");
            Files.write(filePath, "data".getBytes());

            fileStorageService.deleteSupplierImage("test-image.jpg");

            assertFalse(Files.exists(filePath));
        }

        @Test
        void deleteCampaignImageSuccess() throws IOException {
            Path filePath = Files.createDirectories(Path.of(campaignPath)).resolve("campaign-test.jpg");
            Files.write(filePath, "data".getBytes());

            fileStorageService.deleteCampaignImage("campaign-test.jpg");

            assertFalse(Files.exists(filePath));
        }

        @Test
        void deleteInexistingFileShouldNotThrow() {
            assertDoesNotThrow(() -> fileStorageService.deleteProductImage("non-existent.jpg"));
        }

        @Test
        void deleteNullOrEmptyFilenameShouldNotThrow() {
            assertDoesNotThrow(() -> fileStorageService.deleteProductImage(null));
            assertDoesNotThrow(() -> fileStorageService.deleteProductImage(""));
        }
    }

    @Nested
    @DisplayName("Testes de Segurança e Hacking")
    class SecurityTests {

        @Test
        void pathTraversalAttackOnStorage() {
            MockMultipartFile maliciousFile = new MockMultipartFile(
                    "file",
                    "../secrets.txt",
                    "text/plain",
                    "hacked".getBytes()
            );

            String fileName = fileStorageService.storeProductImage(maliciousFile);

            Path storedPath = Path.of(productPath).resolve(fileName);
            assertTrue(storedPath.normalize().startsWith(Path.of(productPath).normalize()));
            assertFalse(fileName.contains(".."));
        }

        @Test
        void pathTraversalAttackOnDelete() throws IOException {
            Path secretFile = tempDir.resolve("important-config.yml");
            Files.write(secretFile, "secret-data".getBytes());

            fileStorageService.deleteProductImage("../important-config.yml");

            assertTrue(Files.exists(secretFile));
        }

        @Test
        void filenameWithSpecialCharacters() {
            MockMultipartFile file = new MockMultipartFile(
                    "file",
                    "foto teste @#$%! óú.png",
                    "image/png",
                    getValidImageBytes()
            );

            String fileName = fileStorageService.storeCategoryImage(file);

            assertNotNull(fileName);
            assertTrue(fileName.endsWith(".png"));
            assertFalse(fileName.contains(" "));
            assertFalse(fileName.contains("@"));
        }

        @Test
        void storageWithNullByte() {
            MockMultipartFile file = new MockMultipartFile(
                    "file",
                    "malicious\0file.jpg",
                    "image/jpeg",
                    getValidImageBytes()
            );

            String fileName = fileStorageService.storeSupplierImage(file);
            assertNotNull(fileName);
            assertFalse(fileName.contains("\0"));
        }
    }
}