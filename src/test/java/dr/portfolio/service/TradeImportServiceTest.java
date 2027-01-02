package dr.portfolio.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.multipart.MultipartFile;

import dr.portfolio.domain.Account;
import dr.portfolio.domain.TradeType;
import dr.portfolio.dto.ImportResult;
import dr.portfolio.dto.TradeCreate;
import dr.portfolio.repositories.TradeRepository;

@ExtendWith(MockitoExtension.class)
class TradeImportServiceTest {

    @Mock
    private AccountService accountService;
    @Mock
    private TradeService tradeService;
    @Mock
    private TradeRepository tradeRepository;
    @Mock
    private PlatformTransactionManager transactionManager;
    @Mock
    private MultipartFile file;

    private TradeImportService importService;

    private static final String HEADER =
            "accountNumber,symbol,quantity,price,tradeDate,type\n";

    @BeforeEach
    void setUp() {
        importService = new TradeImportService(
                accountService, tradeService, tradeRepository, transactionManager);

        Account account = new Account();
        account.setId(UUID.randomUUID());
        lenient().when(accountService.findByNumberAndUsername(anyString(), anyString()))
                .thenReturn(account);
        // A fresh real status per row, like a real transaction manager.
        // A single shared mock status does not behave like separate
        // transactions across rows.
        lenient().when(transactionManager.getTransaction(any()))
                .thenAnswer(inv -> new SimpleTransactionStatus());
        lenient().when(tradeRepository.existsDuplicateTrade(
                any(), anyString(), any(), anyInt(), anyDouble(), any(), any()))
                .thenReturn(false);
    }

    private ImportResult importCsv(String rows) throws IOException {
        byte[] bytes = (HEADER + rows).getBytes(StandardCharsets.UTF_8);
        when(file.getInputStream()).thenReturn(new ByteArrayInputStream(bytes));
        return importService.importTrades(file, "dan");
    }

    @Test
    void duplicateAlreadyRecorded_isSkippedAndReported() throws Exception {
        when(tradeRepository.existsDuplicateTrade(
                any(), anyString(), any(), anyInt(), anyDouble(), any(), any()))
                .thenReturn(true);

        ImportResult result = importCsv(
                "1234,AAPL,100,150.00,01/05/2026,BUY\n");

        assertEquals(0, result.importedCount());
        assertEquals(1, result.duplicateCount());
        assertTrue(result.errors().isEmpty());
        verify(tradeService, never()).buy(any(), anyString());
    }

    @Test
    void sameRowTwiceInOneFile_importedOnlyOnce() throws Exception {
        ImportResult result = importCsv(
                "1234,AAPL,100,150.00,01/05/2026,BUY\n"
                + "1234,AAPL,100,150.00,01/05/2026,BUY\n");

        assertEquals(1, result.importedCount());
        assertEquals(1, result.duplicateCount());
        verify(tradeService, times(1)).buy(any(), anyString());
    }

    @Test
    void oneBadRow_doesNotStopOrRollBackGoodRows() throws Exception {
        lenient().when(tradeService.buy(argThat(t -> "BAD".equals(t.getSymbol())), anyString()))
                .thenThrow(new IllegalArgumentException("boom"));

        ImportResult result = importCsv(
                "1234,AAPL,100,150.00,01/05/2026,BUY\n"
                + "1234,BAD,100,150.00,01/05/2026,BUY\n"
                + "1234,MSFT,50,400.00,01/06/2026,BUY\n");

        assertEquals(2, result.importedCount());
        assertEquals(1, result.errors().size());
        // Each row got its own transaction: good rows committed, bad rolled back.
        verify(transactionManager, times(2)).commit(any());
        verify(transactionManager, times(1)).rollback(any());
    }

    @Test
    void optionExpireRow_rejectedWithClearError_notImportedAsSell() throws Exception {
        ImportResult result = importCsv(
                "1234,AAPL260619C150,2,0,06/19/2026,OPTION_EXPIRE\n");

        assertEquals(0, result.importedCount());
        assertEquals(1, result.errors().size());
        assertTrue(result.errors().get(0).contains("OPTION_EXPIRE"));
        verify(tradeService, never()).sell(any(), anyString());
        verify(tradeService, never()).buy(any(), anyString());
    }

    @Test
    void dollarAndCommaFormattedNumbers_parse() throws Exception {
        ImportResult result = importCsv(
                "1234,aapl,\"1,000\",\"$1,234.56\",01/05/2026,BUY\n");

        assertEquals(1, result.importedCount());
        ArgumentCaptor<TradeCreate> captor = ArgumentCaptor.forClass(TradeCreate.class);
        verify(tradeService).buy(captor.capture(), eq("dan"));
        assertEquals("AAPL", captor.getValue().getSymbol());
        assertEquals(1000, captor.getValue().getQuantity());
        assertEquals(1234.56, captor.getValue().getPrice(), 0.001);
        assertEquals(TradeType.BUY, captor.getValue().getTradeType());
    }

    @Test
    void zeroPriceBuy_rejected() throws Exception {
        ImportResult result = importCsv(
                "1234,AAPL,100,0,01/05/2026,BUY\n");

        assertEquals(0, result.importedCount());
        assertEquals(1, result.errors().size());
        verify(tradeService, never()).buy(any(), anyString());
    }
}
