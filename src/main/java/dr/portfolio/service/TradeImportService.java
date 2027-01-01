package dr.portfolio.service;

import java.io.IOException;
import java.io.InputStreamReader;
import java.text.ParseException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import dr.portfolio.domain.Account;
import dr.portfolio.domain.TradeType;
import dr.portfolio.dto.ImportResult;
import dr.portfolio.dto.TradeCreate;
import dr.portfolio.repositories.TradeRepository;

/**
 * CSV trade import.
 *
 * Deliberately NOT class-level @Transactional: each row imports in its own
 * REQUIRES_NEW transaction, so one bad row rolls back only itself instead of
 * marking a shared transaction rollback-only and taking every good row (and
 * the "Imported: N" count) down with it at commit time.
 */
@Service
public class TradeImportService {

    private final AccountService accountService;
    private final TradeService tradeService;
    private final TradeRepository tradeRepository;
    private final TransactionTemplate rowTransaction;

    public TradeImportService(
            AccountService accountService,
            TradeService tradeService,
            TradeRepository tradeRepository,
            PlatformTransactionManager transactionManager
    ) {
        this.accountService = accountService;
        this.tradeService = tradeService;
        this.tradeRepository = tradeRepository;
        this.rowTransaction = new TransactionTemplate(transactionManager);
        this.rowTransaction.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public ImportResult importTrades(
            MultipartFile file,
            String username
    ) throws IOException {

        List<String> errors = new ArrayList<>();
        List<String> duplicates = new ArrayList<>();
        // Keys of rows successfully imported from this file, so the same row
        // appearing twice in one CSV is only imported once.
        Set<String> importedKeys = new HashSet<>();
        int imported = 0;

        try (
            InputStreamReader reader = new InputStreamReader(file.getInputStream());
            CSVParser parser = CSVFormat.DEFAULT
                .withFirstRecordAsHeader()
                .withTrim()
                .parse(reader)
        ) {
            for (CSVRecord r : parser) {
                try {
                    TradeCreate trade = mapRow(r, username);
                    String key = duplicateKey(trade);

                    if (importedKeys.contains(key)) {
                        duplicates.add(describeRow(r, trade));
                        continue;
                    }

                    boolean wasImported = Boolean.TRUE.equals(
                            rowTransaction.execute(status -> {
                                if (isAlreadyRecorded(trade)) {
                                    return false;
                                }
                                try {
                                    importTrade(trade, username);
                                } catch (ParseException e) {
                                    throw new IllegalArgumentException(e.getMessage(), e);
                                }
                                return true;
                            }));

                    if (wasImported) {
                        importedKeys.add(key);
                        imported++;
                    } else {
                        duplicates.add(describeRow(r, trade));
                    }
                } catch (Exception e) {
                    errors.add("Row " + r.getRecordNumber() + ": " + e.getMessage());
                }
            }
        }

        return new ImportResult(imported, errors, duplicates);
    }

    /**
     * True if a trade with the same account, symbol, type, quantity and
     * price already exists on the same calendar date. Date (not timestamp)
     * granularity, so a manually entered same-day trade also counts as a
     * duplicate of an imported row stamped at noon.
     */
    private boolean isAlreadyRecorded(TradeCreate trade) {
        LocalDate day = trade.getDate().toLocalDate();
        return tradeRepository.existsDuplicateTrade(
                trade.getAccountId(),
                trade.getSymbol(),
                trade.getTradeType(),
                trade.getQuantity(),
                trade.getPrice(),
                day.atStartOfDay(),
                day.plusDays(1).atStartOfDay());
    }

    private String duplicateKey(TradeCreate trade) {
        return trade.getAccountId() + "|" + trade.getSymbol() + "|"
                + trade.getTradeType() + "|" + trade.getQuantity() + "|"
                + trade.getPrice() + "|" + trade.getDate().toLocalDate();
    }

    private String describeRow(CSVRecord r, TradeCreate trade) {
        return "Row " + r.getRecordNumber() + ": " + trade.getTradeType()
                + " " + trade.getQuantity() + " " + trade.getSymbol()
                + " @ " + trade.getPrice()
                + " on " + trade.getDate().toLocalDate()
                + " (already recorded, skipped)";
    }

    private TradeCreate mapRow(
            CSVRecord r,
            String username
    ) {

        Account account =
            accountService.findByNumberAndUsername(
                r.get("accountNumber"),
                username
            );

        TradeType type =
            TradeType.valueOf(r.get("type").trim().toUpperCase());

        if (type == TradeType.OPTION_EXPIRE) {
            // Expire trades need the option workflow (underlying, expiration,
            // strike); importing them as SELLs would corrupt cash and gains.
            throw new IllegalArgumentException(
                    "OPTION_EXPIRE rows cannot be imported; "
                    + "record option expirations through the option trade workflow");
        }

        TradeCreate trade = new TradeCreate();
        trade.setAccountId(account.getId());
        trade.setSymbol(r.get("symbol").trim().toUpperCase());
        trade.setQuantity(parseQuantity(r.get("quantity")));
        trade.setPrice(parsePrice(r.get("price")));

        if (trade.getQuantity() <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }
        if (trade.getPrice() <= 0) {
            throw new IllegalArgumentException(
                    "Price must be greater than 0 for BUY/SELL rows");
        }

        String raw = r.get("tradeDate");

        LocalDateTime tradeDateTime;

        if (raw.contains(":")) {
            // has time
            DateTimeFormatter dtf = DateTimeFormatter.ofPattern("MM/dd/yyyy HH:mm");
            tradeDateTime = LocalDateTime.parse(raw, dtf);
        } else {
            // date only → default time
            DateTimeFormatter df = DateTimeFormatter.ofPattern("MM/dd/yyyy");
            tradeDateTime = LocalDate.parse(raw, df).atTime(12, 0);
        }
        trade.setDate(tradeDateTime);
        trade.setTradeType(type);
        return trade;
    }

    // Broker exports love "$1,234.56" and "1,000"; strip currency/grouping.
    private int parseQuantity(String raw) {
        return Integer.parseInt(raw.replace("$", "").replace(",", "").trim());
    }

    private double parsePrice(String raw) {
        return Double.parseDouble(raw.replace("$", "").replace(",", "").trim());
    }

    private void importTrade(TradeCreate trade, String username) throws ParseException {
        if (trade.getTradeType() == TradeType.BUY) {
            tradeService.buy(trade, username);
        } else if (trade.getTradeType() == TradeType.SELL) {
            tradeService.sell(trade, username);
        } else {
            throw new IllegalArgumentException(
                    "Unsupported trade type for import: " + trade.getTradeType());
        }
    }
}
