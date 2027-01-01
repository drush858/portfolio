package dr.portfolio.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import dr.portfolio.domain.Account;
import dr.portfolio.domain.Holding;
import dr.portfolio.domain.Trade;
import dr.portfolio.domain.TradeType;
import dr.portfolio.dto.AccountSoldTotals;
import dr.portfolio.dto.AccountSymbolTotals;
import dr.portfolio.dto.SoldHoldingsResult;
import dr.portfolio.repositories.CashTransactionRepository;

@ExtendWith(MockitoExtension.class)
class RealizedGainServiceTest {

    @Mock
    private CashTransactionRepository cashTransactionRepository;

    private RealizedGainService realizedGainService;
    private Account account;

    @BeforeEach
    void setUp() {
        realizedGainService = new RealizedGainService(cashTransactionRepository);

        account = new Account();
        account.setId(UUID.randomUUID());
        account.setName("Test Account");

        lenient().when(cashTransactionRepository
                .sumDividendsByAccountAndSymbolAndYear(any(UUID.class), anyString(), anyInt()))
                .thenReturn(BigDecimal.ZERO);
    }

    private Holding holding(String symbol) {
        Holding holding = new Holding();
        holding.setId(UUID.randomUUID());
        holding.setAccount(account);
        holding.setSymbol(symbol);
        return holding;
    }

    private Trade trade(Holding holding, TradeType type, int quantity, double price,
                        LocalDateTime tradeDate) {
        Trade trade = new Trade();
        trade.setId(UUID.randomUUID());
        trade.setHolding(holding);
        trade.setSymbol(holding.getSymbol());
        trade.setTradeType(type);
        trade.setQuantity(quantity);
        trade.setPrice(price);
        trade.setTradeDate(tradeDate);
        return trade;
    }

    @Test
    void priorYearSell_consumesFifoLots_soLaterYearBasisIsCorrect() {
        Holding holding = holding("AAPL");
        List<Trade> trades = List.of(
                trade(holding, TradeType.BUY, 100, 10.0, LocalDateTime.of(2024, 6, 3, 12, 0)),
                trade(holding, TradeType.SELL, 100, 20.0, LocalDateTime.of(2025, 6, 3, 12, 0)),
                trade(holding, TradeType.BUY, 100, 30.0, LocalDateTime.of(2025, 7, 1, 12, 0)),
                trade(holding, TradeType.SELL, 100, 40.0, LocalDateTime.of(2026, 6, 3, 12, 0)));

        SoldHoldingsResult result = realizedGainService.getSoldHoldingsForYear(trades, 2026);

        assertEquals(1, result.accountTotals().size());
        AccountSoldTotals totals = result.accountTotals().get(0);
        assertEquals(4000.0, totals.getTotalProceeds(), 0.001);
        // The 2025 sale consumed the $10 lot, so the 2026 sale matches the $30 lot.
        assertEquals(3000.0, totals.getTotalCostBasis(), 0.001);
        assertEquals(1000.0, totals.getTotalGain(), 0.001);

        // Only the 2026 disposition is reported.
        assertEquals(1, result.soldLotDetails().size());
        assertEquals(1000.0, result.soldLotDetails().get(0).gain(), 0.001);
    }

    @Test
    void expiredOption_reportedAsLossAtZeroProceeds() {
        Holding holding = holding("AAPL260619C00150000");
        List<Trade> trades = List.of(
                trade(holding, TradeType.BUY, 2, 3.0, LocalDateTime.of(2026, 1, 5, 12, 0)),
                trade(holding, TradeType.OPTION_EXPIRE, 2, 0.0, LocalDateTime.of(2026, 6, 19, 12, 0)));

        SoldHoldingsResult result = realizedGainService.getSoldHoldingsForYear(trades, 2026);

        assertEquals(1, result.accountTotals().size());
        AccountSoldTotals totals = result.accountTotals().get(0);
        assertEquals(0.0, totals.getTotalProceeds(), 0.001);
        assertEquals(600.0, totals.getTotalCostBasis(), 0.001);
        assertEquals(-600.0, totals.getTotalGain(), 0.001);
        assertEquals(-600.0, totals.getShortTermGain(), 0.001);
        assertEquals(0.0, totals.getLongTermGain(), 0.001);

        assertEquals(1, result.soldLotDetails().size());
        assertEquals(-600.0, result.soldLotDetails().get(0).gain(), 0.001);
        assertFalse(result.soldLotDetails().get(0).longTerm());
    }

    @Test
    void termClassification_exactlyOneYearIsShortTerm_oneDayMoreIsLongTerm() {
        Holding shortHolding = holding("SHORT");
        Holding longHolding = holding("LONG");
        List<Trade> trades = List.of(
                trade(shortHolding, TradeType.BUY, 10, 10.0, LocalDateTime.of(2025, 1, 1, 12, 0)),
                trade(longHolding, TradeType.BUY, 10, 10.0, LocalDateTime.of(2025, 1, 1, 12, 0)),
                // Exactly one year after purchase: short-term.
                trade(shortHolding, TradeType.SELL, 10, 15.0, LocalDateTime.of(2026, 1, 1, 12, 0)),
                // One year and one day after purchase: long-term.
                trade(longHolding, TradeType.SELL, 10, 15.0, LocalDateTime.of(2026, 1, 2, 12, 0)));

        SoldHoldingsResult result = realizedGainService.getSoldHoldingsForYear(trades, 2026);

        AccountSoldTotals totals = result.accountTotals().get(0);
        assertEquals(50.0, totals.getShortTermGain(), 0.001);
        assertEquals(50.0, totals.getLongTermGain(), 0.001);

        AccountSymbolTotals shortTotals = result.accountSymbolTotals().stream()
                .filter(t -> t.getSymbol().equals("SHORT"))
                .findFirst().orElseThrow();
        AccountSymbolTotals longTotals = result.accountSymbolTotals().stream()
                .filter(t -> t.getSymbol().equals("LONG"))
                .findFirst().orElseThrow();
        assertEquals("Short-Term", shortTotals.getTermLabel());
        assertEquals("Long-Term", longTotals.getTermLabel());
    }
}
