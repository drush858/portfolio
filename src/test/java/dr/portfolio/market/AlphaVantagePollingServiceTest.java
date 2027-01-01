package dr.portfolio.market;

import static org.mockito.Mockito.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import dr.portfolio.repositories.HoldingRepository;

@ExtendWith(MockitoExtension.class)
class AlphaVantagePollingServiceTest {

    @Mock
    private CompositePriceProvider priceProvider;
    @Mock
    private PriceCache priceCache;
    @Mock
    private HoldingRepository holdingRepository;

    private AlphaVantagePollingService pollingService;

    @BeforeEach
    void setUp() {
        pollingService = new AlphaVantagePollingService(
                priceProvider, priceCache, holdingRepository);
        pollingService.trackSymbol("AAA");
        pollingService.trackSymbol("BBB");
    }

    @Test
    void throwingSymbol_doesNotWedgePolling_nextSymbolStillRefreshes() {
        when(priceProvider.fetchPrice("AAA"))
                .thenThrow(new RuntimeException("API down"));
        when(priceProvider.fetchPrice("BBB")).thenReturn(42.0);

        pollingService.refreshOneSymbol(); // AAA throws, must be caught
        pollingService.refreshOneSymbol(); // must have advanced to BBB

        verify(priceProvider).fetchPrice("AAA");
        verify(priceProvider).fetchPrice("BBB");
        verify(priceCache).update("BBB", 42.0);
    }

    @Test
    void nullPrice_stillAdvancesToNextSymbol() {
        when(priceProvider.fetchPrice("AAA")).thenReturn(null);
        when(priceProvider.fetchPrice("BBB")).thenReturn(42.0);

        pollingService.refreshOneSymbol();
        pollingService.refreshOneSymbol();

        verify(priceCache, never()).update(eq("AAA"), anyDouble());
        verify(priceCache).update("BBB", 42.0);
    }
}
