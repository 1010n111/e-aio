package com.eaio.platform.infrastructure.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import com.eaio.platform.application.file.FileParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class FileStorageLocation {

    private static final Logger log = LoggerFactory.getLogger(FileStorageLocation.class);

    private final Path root;

    public FileStorageLocation(@Value("${eaio.file.local-root:" + FileParams.DEFAULT_LOCAL_ROOT + "}") String root) {
        this.root = normalize(root);
    }

    public Path root() {
        return root;
    }

    private static Path normalize(String configured) {
        String value = configured == null ? "" : configured.trim();
        if (value.isEmpty()) {
            value = FileParams.DEFAULT_LOCAL_ROOT;
        }
        value = value.replace("${user.home}", System.getProperty("user.home", "."));
        if (value.startsWith("~")) {
            value = System.getProperty("user.home", ".") + value.substring(1);
        }
        Path path = Paths.get(value).toAbsolutePath().normalize();
        try {
            Files.createDirectories(path);
            return path.toRealPath();
        } catch (IOException e) {
            log.warn("根目录真实路径解析失败（按规范化路径继续，稍后由启动校验拒绝启动）：{}", path, e);
            return path;
        }
    }
}
