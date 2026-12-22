package com.eaio.platform.infrastructure.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(FileStorageConfig.EaioFileProperties.class)
public class FileStorageConfig {

    @ConfigurationProperties(prefix = "eaio.file")
    public record EaioFileProperties(String storageType) {

        public String storageTypeOrDefault() {
            return storageType == null || storageType.isBlank() ? LocalFileStorage.TYPE : storageType.trim();
        }
    }
}
