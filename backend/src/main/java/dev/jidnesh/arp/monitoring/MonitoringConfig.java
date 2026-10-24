package dev.jidnesh.arp.monitoring;

import dev.jidnesh.arp.config.ConditionalOnRole;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class MonitoringConfig {

    @Bean
    HttpClient monitoringHttpClient() {
        return HttpClient.newBuilder()
                // Following redirects would let a public URL bounce the check to a private address.
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    @Configuration
    @EnableScheduling
    @ConditionalOnRole(ConditionalOnRole.WORKER)
    static class WorkerScheduling {
    }
}
