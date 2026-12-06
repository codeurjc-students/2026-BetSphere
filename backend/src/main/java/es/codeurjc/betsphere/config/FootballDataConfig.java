package es.codeurjc.betsphere.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import es.codeurjc.betsphere.client.footballdata.FootballDataClient;
import es.codeurjc.betsphere.client.footballdata.FootballDataMapper;

@Configuration
public class FootballDataConfig {

    @Bean
    FootballDataClient footballDataClient(
            @Value("${football-data.api-token:}") String apiToken,
            @Value("${football-data.connect-timeout-ms:5000}") int connectTimeout,
            @Value("${football-data.read-timeout-ms:15000}") int readTimeout) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(connectTimeout)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofMillis(readTimeout));
        RestClient restClient = RestClient.builder().baseUrl("https://api.football-data.org/v4")
                .requestFactory(factory).build();
        return new FootballDataClient(restClient, apiToken, new FootballDataMapper());
    }
}
