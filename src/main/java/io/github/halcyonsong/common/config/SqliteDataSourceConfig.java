package io.github.halcyonsong.common.config;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * SQLite 数据文件所在目录不会由驱动自动创建，这里在容器启动早期确保目录存在。
 */
@Configuration
public class SqliteDataSourceConfig {

    private static final String JDBC_P6SPY_SQLITE_PREFIX = "jdbc:p6spy:sqlite:";

    private static final String JDBC_SQLITE_PREFIX = "jdbc:sqlite:";

    @Bean
    public static BeanFactoryPostProcessor sqliteDataDirectoryInitializer(Environment environment) {
        return beanFactory -> {
            String url = environment.getProperty("spring.datasource.url");
            String path;
            if (url != null && url.startsWith(JDBC_P6SPY_SQLITE_PREFIX)) {
                path = url.substring(JDBC_P6SPY_SQLITE_PREFIX.length());
            } else if (url != null && url.startsWith(JDBC_SQLITE_PREFIX)) {
                path = url.substring(JDBC_SQLITE_PREFIX.length());
            } else {
                return;
            }
            int queryIndex = path.indexOf('?');
            if (queryIndex >= 0) {
                path = path.substring(0, queryIndex);
            }
            if (path.startsWith("file:")) {
                path = path.substring("file:".length());
            }
            if (path.isBlank() || ":memory:".equals(path)) {
                return;
            }

            Path parent = Path.of(path).toAbsolutePath().normalize().getParent();
            if (parent == null) {
                return;
            }

            try {
                Files.createDirectories(parent);
            } catch (IOException exception) {
                throw new IllegalStateException("无法创建 SQLite 数据目录: " + parent, exception);
            }
        };
    }
}
