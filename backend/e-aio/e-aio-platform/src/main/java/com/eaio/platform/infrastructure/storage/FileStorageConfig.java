package com.eaio.platform.infrastructure.storage;

import com.eaio.common.exception.SystemException;
import io.minio.MinioClient;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({FileStorageConfig.EaioFileProperties.class, FileStorageConfig.S3Properties.class})
public class FileStorageConfig {

    @ConfigurationProperties(prefix = "eaio.file")
    public record EaioFileProperties(String storageType) {

        public String storageTypeOrDefault() {
            return storageType == null || storageType.isBlank() ? LocalFileStorage.TYPE : storageType.trim();
        }
    }

    @ConfigurationProperties(prefix = "eaio.file.s3")
    public record S3Properties(String endpoint, String bucket, String accessKey, String secretKey,
            String region, String prefix) {

        public String regionOrDefault() {
            return region == null || region.isBlank() ? "us-east-1" : region.trim();
        }

        public String prefixOrDefault() {
            String value = prefix == null || prefix.isBlank() ? "files" : prefix.trim();
            while (value.startsWith("/")) {
                value = value.substring(1);
            }
            while (value.endsWith("/")) {
                value = value.substring(0, value.length() - 1);
            }
            return value.isBlank() ? "files" : value;
        }
    }

    @Bean
    @Profile("s3")
    MinioClient minioClient(S3Properties properties) {
        return MinioClient.builder()
                .endpoint(require(properties.endpoint(), "eaio.file.s3.endpoint"))
                .region(properties.regionOrDefault())
                .credentials(require(properties.accessKey(), "eaio.file.s3.access-key"),
                        require(properties.secretKey(), "eaio.file.s3.secret-key"))
                .build();
    }

    private static String require(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new SystemException("S3 配置缺失：" + name);
        }
        return value.trim();
    }
}
