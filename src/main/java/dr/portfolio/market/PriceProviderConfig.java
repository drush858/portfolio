package dr.portfolio.market;

import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

@Configuration
public class PriceProviderConfig {

    /**
     * Shared RestTemplate with bounded timeouts. The default has infinite
     * connect/read timeouts, so one hung API call could block the price
     * polling scheduler thread (and any request thread) forever.
     */
    @Bean
    RestTemplate restTemplate() {
        SimpleClientHttpRequestFactory factory =
                new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        return new RestTemplate(factory);
    }

    // Providers are declared only here (not also @Service), so the
    // composite gets exactly one of each instead of two of each.
    // Finnhub first: its free tier allows ~60 calls/min, while Alpha
    // Vantage free tier is ~25 calls/day and would be exhausted within
    // minutes of 15-second polling. Alpha Vantage is the fallback.
    @Bean
    @Order(1)
    PriceProvider finnhub(RestTemplate restTemplate) {
        return new FinnhubPriceProvider(restTemplate);
    }

    @Bean
    @Order(2)
    PriceProvider alphaVantage(AlphaVantageClient client) {
        return new AlphaVantagePriceProvider(client);
    }
}
