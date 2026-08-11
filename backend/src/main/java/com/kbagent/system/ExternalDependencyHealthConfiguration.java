package com.kbagent.system;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;

@Configuration
public class ExternalDependencyHealthConfiguration {

    private static final int TIMEOUT_MILLIS = 1_500;

    @Bean("minio")
    HealthIndicator minioHealthIndicator(
            @Value("${kbagent.storage.minio-endpoint}") String endpoint
    ) {
        return () -> checkHttpHealth(endpoint + "/minio/health/live");
    }

    @Bean("milvus")
    HealthIndicator milvusHealthIndicator(
            @Value("${kbagent.vector.milvus-host}") String host,
            @Value("${kbagent.vector.milvus-port}") int port
    ) {
        return () -> checkTcpHealth(host, port);
    }

    private Health checkHttpHealth(String url) {
        try {
            HttpURLConnection connection = (HttpURLConnection) URI.create(url).toURL().openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(TIMEOUT_MILLIS);
            connection.setReadTimeout(TIMEOUT_MILLIS);
            int status = connection.getResponseCode();
            connection.disconnect();
            if (status >= 200 && status < 300) {
                return Health.up().withDetail("endpoint", url).build();
            }
            return Health.down().withDetail("endpoint", url).withDetail("status", status).build();
        } catch (Exception exception) {
            return Health.down(exception).withDetail("endpoint", url).build();
        }
    }

    private Health checkTcpHealth(String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), TIMEOUT_MILLIS);
            return Health.up().withDetail("host", host).withDetail("port", port).build();
        } catch (Exception exception) {
            return Health.down(exception).withDetail("host", host).withDetail("port", port).build();
        }
    }
}
